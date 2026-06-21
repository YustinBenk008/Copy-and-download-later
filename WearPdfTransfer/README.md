# Wear PDF Transfer - Guía de Uso y Documentación

## Descripción del Proyecto

Este proyecto contiene dos aplicaciones Android que trabajan juntas para transferir y visualizar archivos PDF en un smartwatch con Wear OS:

1. **App Móvil (`mobile`)**: Aplicación para teléfono Android que permite seleccionar archivos PDF y enviarlos al reloj.
2. **App Wear OS (`wear`)**: Aplicación para el smartwatch que recibe los PDFs y permite visualizarlos.

## Estructura del Proyecto

```
WearPdfTransfer/
├── mobile/                 # App para teléfono Android
│   ├── src/main/
│   │   ├── java/com/example/wearpdftransfer/
│   │   │   ├── MainActivity.kt
│   │   │   └── MobileViewModel.kt
│   │   ├── res/
│   │   └── AndroidManifest.xml
│   └── build.gradle.kts
├── wear/                   # App para Wear OS
│   ├── src/main/
│   │   ├── java/com/example/wearpdftransfer/
│   │   │   ├── MainActivity.kt
│   │   │   ├── WearViewModel.kt
│   │   │   ├── PdfReceiverService.kt
│   │   │   └── PdfViewerScreen.kt
│   │   ├── res/
│   │   └── AndroidManifest.xml
│   └── build.gradle.kts
├── shared/                 # Módulo compartido
│   ├── src/main/java/com/example/shared/
│   │   ├── Models.kt
│   │   ├── WearableConnectionManager.kt
│   │   └── FileTransferManager.kt
│   └── build.gradle.kts
├── build.gradle.kts        # Build file raíz
└── settings.gradle.kts     # Configuración del proyecto
```

## Permisos Requeridos

### App Móvil (Android)

| Permiso | Razón de uso |
|---------|--------------|
| `BLUETOOTH` | Comunicación básica Bluetooth con el wearable |
| `BLUETOOTH_ADMIN` | Gestión de conexiones Bluetooth |
| `BLUETOOTH_CONNECT` (Android 12+) | Conexión explícita a dispositivos Bluetooth |
| `READ_MEDIA_DOCUMENTS` (Android 13+) | Acceso a documentos PDF via Storage Access Framework |
| `INTERNET` | Para servicios de Google Play (opcional) |

**Nota**: NO se usan permisos legacy de almacenamiento. Se utiliza Storage Access Framework (Intent.ACTION_OPEN_DOCUMENT) que no requiere permisos especiales.

### App Wear OS

| Permiso | Razón de uso |
|---------|--------------|
| `BLUETOOTH` | Comunicación con el teléfono |
| `BLUETOOTH_ADMIN` | Gestión de conexiones |
| `BLUETOOTH_CONNECT` (Android 12+) | Conexión Bluetooth |
| `WRITE_EXTERNAL_STORAGE` (hasta API 28) | Almacenamiento interno de PDFs recibidos |
| `FOREGROUND_SERVICE` | Servicio en segundo plano para recibir archivos |
| `WAKE_LOCK` | Mantener el dispositivo activo durante la transferencia |

## Cómo Probar la Comunicación

### Requisitos Previos

1. **Android Studio**: Versión Hedgehog (2023.1.1) o superior
2. **SDK de Wear OS**: API 30+ instalado
3. **Dispositivos**:
   - Opción A: Dispositivo físico Android + Wear OS emparejados
   - Opción B: Emulador de Android + Emulador de Wear OS emparejados

### Configuración con Emuladores

#### Paso 1: Crear y configurar el emulador de Wear OS

1. En Android Studio, ve a **Device Manager**
2. Crea un nuevo dispositivo virtual con:
   - Tipo: Wear OS
   - API Level: 30 o superior
   - Forma: Circular o cuadrada (según preferencia)
3. Inicia el emulador

#### Paso 2: Emparejar los emuladores

1. Abre una terminal y ejecuta:
   ```bash
   adb devices
   ```
2. Deberías ver ambos emuladores listados
3. Configura el redireccionamiento de puertos si es necesario:
   ```bash
   adb -s <wear_emulator_id> forward tcp:5601 tcp:5601
   ```

#### Paso 3: Instalar las aplicaciones

1. Ejecuta la app `mobile` en el emulador de teléfono
2. Ejecuta la app `wear` en el emulador de reloj

**Nota importante**: Los emuladores pueden tener limitaciones con la API de Wearable Data Layer. Para pruebas completas, se recomienda usar dispositivos físicos.

### Configuración con Dispositivos Físicos

1. **Empareja tu reloj Wear OS con tu teléfono** siguiendo las instrucciones de la app "Wear OS" de Google
2. **Habilita la depuración USB** en ambos dispositivos:
   - Teléfono: Settings > Developer Options > USB Debugging
   - Reloj: Settings > System > Developer Options > Debug over Bluetooth
3. **Verifica la conexión**:
   ```bash
   adb devices
   ```
4. **Instala ambas apps**:
   ```bash
   ./gradlew installDebug  # Instala ambas apps
   ```

### Flujo de Prueba

1. **Abrir la app móvil** ("Wear PDF Transfer")
2. **Verificar conexión**: Debe mostrar "Conectado al reloj" en verde
3. **Seleccionar PDF**: Toca "Seleccionar PDF" y elige un archivo PDF pequeño (< 5MB)
4. **Observar progreso**: Verás una barra de progreso durante la transferencia
5. **Recibir notificación en el reloj**: El wearable mostrará una notificación
6. **Abrir app en el reloj**: Verás el PDF en la lista
7. **Visualizar PDF**: Toca el PDF para abrirlo y usa los controles para navegar entre páginas

## Arquitectura Técnica

### Comunicación vía Wearable Data Layer

El proyecto utiliza dos componentes principales de la Wearable Data Layer API:

1. **Capability API**: Para verificar que la app del reloj está instalada y conectada
   ```kotlin
   val capabilityInfo = capabilityClient
       .getCapability(CAPABILITY_PDF_RECEIVER, FILTER_REACHABLE)
       .await()
   ```

2. **Channel API**: Para transferir archivos grandes (más de 100KB)
   ```kotlin
   val channel = channelClient.openConnection(nodeId, "/pdf_file/nombre.pdf").await()
   val outputStream = channelClient.getOutputStream(channel).await()
   // Escribir datos...
   ```

### Por qué Channel API en vez de DataMap

- **DataMap**: Límite práctico de ~100KB, adecuado solo para mensajes pequeños
- **Channel API**: Sin límite práctico, streaming directo de datos, ideal para archivos

### MVVM + StateFlow

Ambas apps siguen el patrón MVVM:
- **ViewModel**: Maneja la lógica de negocio y estado
- **StateFlow**: Proporciona estados reactivos a la UI
- **Compose**: UI declarativa que observa los estados

## Solución de Problemas Comunes

### "No hay dispositivo wearable conectado"

1. Verifica que el reloj esté emparejado con el teléfono
2. Asegúrate de que la app `wear` esté instalada en el reloj
3. Revisa que Bluetooth esté activado en ambos dispositivos
4. Reinicia ambos dispositivos si es necesario

### "Error en la transferencia"

1. Verifica que el PDF no sea demasiado grande (> 10MB)
2. Comprueba que haya suficiente espacio en el reloj
3. Intenta con un archivo más pequeño primero

### La app del reloj no aparece en la lista

1. Verifica el `AndroidManifest.xml` del wear:
   - Capability correctamente declarada
   - Service registrado con el intent-filter correcto
2. Reinstala la app del reloj
3. Limpia caché de datos de Wear OS en el teléfono

## Consideraciones de Rendimiento

1. **Tamaño de PDF**: Se recomienda archivos < 5MB para mejor experiencia
2. **Renderizado**: El visor usa `PdfRenderer` nativo, optimizado para pantallas pequeñas
3. **Memoria**: Los bitmaps se liberan automáticamente al cambiar de página o salir
4. **Batería**: Las transferencias grandes pueden consumir batería significativa

## Próximas Mejoras Sugeridas

- [ ] Compresión de PDF antes de enviar
- [ ] Vista previa de portada en la lista
- [ ] Modo landscape automático para mejor legibilidad
- [ ] Marcadores y anotaciones básicas
- [ ] Sincronización de posición de lectura entre dispositivos
