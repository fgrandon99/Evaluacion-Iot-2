package com.example.iot2.data.remote

import android.content.Context
import android.util.Log
import com.example.iot2.data.model.HistoryEntry
import com.example.iot2.data.model.IoTDeviceState
import com.example.iot2.data.model.LightChangeSource
import com.example.iot2.data.model.PirSensorState
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class FirestoreDeviceSnapshot(
    val isLightOn: Boolean,
    val pirSensorState: PirSensorState,
    val motionDetected: Boolean,
    val lastChangeSource: LightChangeSource,
    val lastUpdatedMillis: Long,
    val esp32IpAddress: String?
)

class FirestoreIoTDataSource(context: Context) {

    private val appContext = context.applicationContext

    private fun dbOrNull(): FirebaseFirestore? {
        return try {
            if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                FirebaseFirestore.getInstance()
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error inicializando FirebaseFirestore", e)
            null
        }
    }

    suspend fun saveDeviceState(state: IoTDeviceState, userIdentifier: String?): Result<Unit> {
        val db = dbOrNull()
            ?: return Result.failure(IllegalStateException("Firebase no configurado"))
        return try {
            val payload = hashMapOf(
                "deviceId" to DEVICE_DOC_ID,
                "deviceName" to "LuzInteligente",
                "isLightOn" to state.isLightOn,
                "mode" to if (state.pirSensorState == PirSensorState.ACTIVE) "AUTO" else "MANUAL",
                "pirSensorState" to state.pirSensorState.name,
                "motionDetected" to state.motionDetected,
                "connectionState" to state.connectionState.name,
                "transport" to state.transport.name,
                "connectedTarget" to (state.connectedTarget ?: ""),
                "esp32Ip" to (state.esp32IpAddress ?: ""),
                "lastChangeSource" to state.lastChangeSource.name,
                "lastUpdatedMillis" to state.lastUpdatedMillis,
                "updatedBy" to (userIdentifier ?: "anonimo"),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION_DEVICES)
                .document(DEVICE_DOC_ID)
                .set(payload, SetOptions.merge())
                .await()
            Log.d(TAG, "Estado guardado en Firestore: devices/$DEVICE_DOC_ID (luz=${state.isLightOn})")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error guardando estado en Firestore: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun addHistoryEntry(
        entry: HistoryEntry,
        userIdentifier: String?,
        transport: String
    ): Result<Unit> {
        val db = dbOrNull()
            ?: return Result.failure(IllegalStateException("Firebase no configurado"))
        return try {
            val payload = hashMapOf(
                "entryId" to entry.id,
                "deviceId" to DEVICE_DOC_ID,
                "isLightOn" to entry.isLightOn,
                "action" to if (entry.isLightOn) "ON" else "OFF",
                "source" to entry.source.name,
                "sourceLabel" to entry.source.label,
                "transport" to transport,
                "timestampMillis" to entry.timestampMillis,
                "userEmail" to (userIdentifier ?: "anonimo"),
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION_HISTORY)
                .document(entry.id.toString())
                .set(payload)
                .await()
            Log.d(TAG, "Evento guardado en Firestore: history/${entry.id}")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error guardando historial en Firestore: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun clearHistory(): Result<Unit> {
        val db = dbOrNull()
            ?: return Result.failure(IllegalStateException("Firebase no configurado"))
        return try {
            val snapshot = db.collection(COLLECTION_HISTORY).get().await()
            if (snapshot.isEmpty) return Result.success(Unit)
            val batch = db.batch()
            snapshot.documents.forEach { doc ->
                batch.delete(doc.reference)
            }
            batch.commit().await()
            Log.d(TAG, "Historial eliminado en Firestore (${snapshot.size()} registros)")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error limpiando historial en Firestore: ${e.message}", e)
            Result.failure(e)
        }
    }

    fun observeDeviceState(onError: (String) -> Unit = {}): Flow<FirestoreDeviceSnapshot?> = callbackFlow {
        val db = dbOrNull()
        if (db == null) {
            trySend(null)
            close()
            return@callbackFlow
        }

        val registration = db.collection(COLLECTION_DEVICES)
            .document(DEVICE_DOC_ID)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error escuchando devices/$DEVICE_DOC_ID: ${error.message}", error)
                    onError(error.message ?: error.code.name)
                    return@addSnapshotListener
                }
                if (snapshot == null || !snapshot.exists()) {
                    return@addSnapshotListener
                }
                val isLightOn = snapshot.getBoolean("isLightOn") ?: false
                val pirStateName = snapshot.getString("pirSensorState") ?: PirSensorState.ACTIVE.name
                val pirState = runCatching { PirSensorState.valueOf(pirStateName) }
                    .getOrDefault(PirSensorState.ACTIVE)
                val motion = snapshot.getBoolean("motionDetected") ?: false
                val sourceName = snapshot.getString("lastChangeSource") ?: LightChangeSource.SYSTEM.name
                val source = runCatching { LightChangeSource.valueOf(sourceName) }
                    .getOrDefault(LightChangeSource.SYSTEM)
                val updatedMillis = snapshot.getLong("lastUpdatedMillis") ?: 0L
                val ip = snapshot.getString("esp32Ip")?.takeIf { it.isNotBlank() }

                trySend(
                    FirestoreDeviceSnapshot(
                        isLightOn = isLightOn,
                        pirSensorState = pirState,
                        motionDetected = motion,
                        lastChangeSource = source,
                        lastUpdatedMillis = updatedMillis,
                        esp32IpAddress = ip
                    )
                )
            }

        awaitClose { registration.remove() }
    }

    fun observeHistory(
        limitCount: Long = 60L,
        onError: (String) -> Unit = {}
    ): Flow<List<HistoryEntry>> = callbackFlow {
        val db = dbOrNull()
        if (db == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val registration = db.collection(COLLECTION_HISTORY)
            .orderBy("timestampMillis", Query.Direction.DESCENDING)
            .limit(limitCount)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error escuchando history: ${error.message}", error)
                    onError(error.message ?: error.code.name)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                val list = snapshot.documents.mapNotNull { doc ->
                    val ts = doc.getLong("timestampMillis") ?: return@mapNotNull null
                    val id = doc.getLong("entryId") ?: ts
                    val isLightOn = doc.getBoolean("isLightOn") ?: false
                    val sourceName = doc.getString("source") ?: LightChangeSource.SYSTEM.name
                    val source = runCatching { LightChangeSource.valueOf(sourceName) }
                        .getOrDefault(LightChangeSource.SYSTEM)

                    HistoryEntry(
                        id = id,
                        isLightOn = isLightOn,
                        timestampMillis = ts,
                        source = source
                    )
                }
                trySend(list)
            }

        awaitClose { registration.remove() }
    }

    companion object {
        private const val TAG = "FirestoreIoT"
        private const val COLLECTION_DEVICES = "devices"
        private const val DEVICE_DOC_ID = "esp32_luz_1"
        private const val COLLECTION_HISTORY = "history"
    }
}
