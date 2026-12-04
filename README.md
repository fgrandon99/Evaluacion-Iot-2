# Cómo pasar la app de Android Studio a tu celular Android

Tienes **dos formas** de pasar e instalar la aplicación en tu celular real:

---

## Opción 1: Directamente desde Android Studio por cable USB (Recomendada)

1. **Activa las Opciones de desarrollador en tu celular:**
   - Ve a **Ajustes** > **Acerca del teléfono** (o *Información del teléfono*).
   - Toca **7 veces** seguidas sobre **Número de compilación** hasta que aparezca *"¡Ahora eres desarrollador!"*.
2. **Activa la Depuración por USB:**
   - Ve a **Ajustes** > **Sistema** > **Opciones de desarrollador** (en algunos teléfonos está directo en Ajustes).
   - Activa **Depuración por USB** (*USB Debugging*).
3. **Conecta el celular al PC por cable USB:**
   - Si el celular pregunta *"¿Permitir depuración USB?"*, marca **"Permitir siempre desde esta computadora"** y toca **Permitir**.
   - Si pregunta el modo USB, selecciona **Transferencia de archivos (MTP)**.
4. **Abre el proyecto en Android Studio:**
   - Abre la carpeta `IoT2` en Android Studio y espera a que termine el *Gradle Sync*.
   - En la barra superior de Android Studio, verifica que aparezca el nombre de tu celular en el selector de dispositivos.
   - Haz clic en el botón **Run (▶)** (o presiona `Shift + F10`).
   - Android Studio compilará e instalará la app automáticamente en tu celular y la abrirá.

---

## Opción 2: Generando e instalando el archivo APK (sin cable USB para instalar)

1. Abre la carpeta `IoT2` en Android Studio.
2. En el menú superior ve a:
   **Build** > **Build Bundle(s) / APK(s)** > **Build APK(s)**.
3. Cuando termine, aparecerá una notificación abajo a la derecha; haz clic en **locate** (o busca el archivo manualmente en `IoT2\app\build\outputs\apk\debug\app-debug.apk`).
4. Pasa el archivo `app-debug.apk` a tu celular (por cable USB, Google Drive, correo o WhatsApp).
5. En tu celular, abre el archivo `app-debug.apk` desde el administrador de archivos.
6. Si Android te pide permiso, habilita **Instalar aplicaciones desconocidas** (o *Fuentes desconocidas*) para esa app y toca **Instalar**.



# Verificaciones Antigravity
Verificación
Se ejecutó .\gradlew.bat testDebugUnitTest assembleDebug --no-daemon en IoT2: BUILD SUCCESSFUL (pruebas unitarias de ExampleUnitTest.kt y generación del APK debug en app-debug.apk exitosos).

El sketch sketch_dec2a.ino no se compiló localmente porque arduino-cli no está disponible en el sistema; deberás cargarlo al ESP32 desde Arduino IDE.

Qué revisar al momento de probar Arduino IDE: sube sketch_dec2a.ino al ESP32. Si deseas usar también Wi-Fi, reemplaza TU_WIFI_SSID y TU_WIFI_PASSWORD por los datos de tu red 2.4 GHz.

Bluetooth en el celular: empareja "LuzInteligente" en los ajustes de Bluetooth de Android y luego selecciónalo en Conectar BT / Wi-Fi dentro de la app.

Firebase Console (iot2-2e407): asegúrate de tener habilitado el método Correo electrónico/contraseña en Authentication y reglas en Cloud Firestore que permitan lectura/escritura a usuarios autenticados (request.auth != null).
