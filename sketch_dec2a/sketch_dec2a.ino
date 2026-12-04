#include "BluetoothSerial.h"

#if !defined(CONFIG_BT_ENABLED) || !defined(CONFIG_BLUEDROID_ENABLED)
#error Bluetooth Classic no esta habilitado en esta placa ESP32
#endif

// Bluetooth Classic SPP
BluetoothSerial SerialBT;

// Pines ESP32 DevKit V1
const int PIN_PIR = 27;
const int PIN_LED = 26;

// Estados del sistema
bool luzEncendida = false;
bool modoAutomatico = true;
bool sensorActivo = true;
const char* pirEstado = "ACTIVE"; // ACTIVE | STANDBY | INACTIVE

// Buffer para recibir comandos
char comando[32];
byte indice = 0;

// Control de cambios
int movimientoAnterior = -1;
bool luzAnterior = false;
bool modoAnterior = false;
bool clienteBtAnterior = false;

// --------------------------------------------------
// ENVIAR ESTADO A ANDROID Y MONITOR SERIAL
// --------------------------------------------------
void enviarEstado(int movimiento) {
  const char* luz = luzEncendida ? "ON" : "OFF";
  const char* modo = modoAutomatico ? "AUTO" : "MANUAL";
  const char* mov = movimiento ? "SI" : "NO";

  Serial.print("LUZ:");
  Serial.print(luz);
  Serial.print(",MODO:");
  Serial.print(modo);
  Serial.print(",MOVIMIENTO:");
  Serial.print(mov);
  Serial.print(",PIR:");
  Serial.println(pirEstado);

  if (SerialBT.hasClient()) {
    SerialBT.print("LUZ:");
    SerialBT.print(luz);
    SerialBT.print(",MODO:");
    SerialBT.print(modo);
    SerialBT.print(",MOVIMIENTO:");
    SerialBT.print(mov);
    SerialBT.print(",PIR:");
    SerialBT.println(pirEstado);
  }
}

// --------------------------------------------------
// APLICAR COMANDOS
// --------------------------------------------------
void aplicarComando(char* cmd, int movimiento) {
  // Convertir comando a mayusculas
  for (int i = 0; cmd[i]; i++) {
    if (cmd[i] >= 'a' && cmd[i] <= 'z') {
      cmd[i] -= 32;
    }
  }

  Serial.print("Comando recibido: ");
  Serial.println(cmd);

  if (strcmp(cmd, "ON") == 0) {
    modoAutomatico = false;
    if (sensorActivo) {
      pirEstado = "STANDBY";
    }
    luzEncendida = true;
  } else if (strcmp(cmd, "OFF") == 0) {
    modoAutomatico = false;
    if (sensorActivo) {
      pirEstado = "STANDBY";
    }
    luzEncendida = false;
  } else if (strcmp(cmd, "AUTO") == 0 || strcmp(cmd, "PIR:ACTIVE") == 0) {
    sensorActivo = true;
    modoAutomatico = true;
    pirEstado = "ACTIVE";
  } else if (strcmp(cmd, "MANUAL") == 0 || strcmp(cmd, "PIR:STANDBY") == 0) {
    sensorActivo = true;
    modoAutomatico = false;
    pirEstado = "STANDBY";
  } else if (strcmp(cmd, "PIR:INACTIVE") == 0) {
    sensorActivo = false;
    modoAutomatico = false;
    pirEstado = "INACTIVE";
  } else if (strcmp(cmd, "STATUS") == 0) {
    enviarEstado(movimiento);
    return;
  } else {
    Serial.println("Comando no valido");
    return;
  }

  // Actualizar LED
  digitalWrite(PIN_LED, luzEncendida ? HIGH : LOW);

  // Informar nuevo estado
  int nuevoMovimiento = sensorActivo ? digitalRead(PIN_PIR) : LOW;
  enviarEstado(nuevoMovimiento);
}

// --------------------------------------------------
// RECIBIR COMANDOS BLUETOOTH
// --------------------------------------------------
void recibirBluetooth(int movimiento) {
  while (SerialBT.available()) {
    char caracter = SerialBT.read();

    if (caracter == '\n' || caracter == '\r') {
      if (indice > 0) {
        comando[indice] = '\0';
        aplicarComando(comando, movimiento);
        indice = 0;
      }
    } else if (indice < sizeof(comando) - 1) {
      comando[indice++] = caracter;
    } else {
      indice = 0;
    }
  }
}

// --------------------------------------------------
// CONFIGURACION INICIAL
// --------------------------------------------------
void setup() {
  Serial.begin(115200);
  delay(200);

  pinMode(PIN_PIR, INPUT);
  pinMode(PIN_LED, OUTPUT);
  digitalWrite(PIN_LED, LOW);

  // Iniciar Bluetooth Classic
  if (!SerialBT.begin("LuzInteligente")) {
    Serial.println("ERROR: No se pudo iniciar Bluetooth Classic");
  } else {
    Serial.println("SISTEMA IOT INICIADO");
    Serial.println("Bluetooth: LuzInteligente");
    Serial.println("Esperando conexion Android...");
  }
}

// --------------------------------------------------
// BUCLE PRINCIPAL
// --------------------------------------------------
void loop() {
  int movimiento = sensorActivo ? digitalRead(PIN_PIR) : LOW;

  // Detectar conexion/desconexion de cliente Bluetooth
  bool clienteBtActual = SerialBT.hasClient();
  if (clienteBtActual != clienteBtAnterior) {
    clienteBtAnterior = clienteBtActual;
    if (clienteBtActual) {
      Serial.println("Cliente Bluetooth conectado!");
      delay(150);
      enviarEstado(movimiento);
    } else {
      Serial.println("Cliente Bluetooth desconectado.");
    }
  }

  // Recibir comandos de Android
  recibirBluetooth(movimiento);

  // Actualizar lectura despues de procesar comandos
  movimiento = sensorActivo ? digitalRead(PIN_PIR) : LOW;

  // Funcionamiento automatico
  if (modoAutomatico && sensorActivo) {
    luzEncendida = (movimiento == HIGH);
  }

  // Control fisico del LED
  digitalWrite(PIN_LED, luzEncendida ? HIGH : LOW);

  // Detectar cambios de estado
  if (movimiento != movimientoAnterior ||
      luzEncendida != luzAnterior ||
      modoAutomatico != modoAnterior) {
    enviarEstado(movimiento);

    movimientoAnterior = movimiento;
    luzAnterior = luzEncendida;
    modoAnterior = modoAutomatico;
  }

  delay(80);
}
