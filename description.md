Crea una aplicación de dados en 3D para Android con física realista y opción para elegir entre 1 dado o 2 dados.

### Objetivo

Desarrollar una app móvil limpia, rápida y fácil de usar donde el usuario pueda seleccionar lanzar 1 dado o 2 dados de 6 caras (D6) en un entorno 3D, lanzarlos tocando la pantalla, con un botón o agitando el dispositivo, y ver con claridad el número obtenido.

### Requisitos funcionales

1. **Selector de cantidad de dados:**
   - Permite alternar fácilmente entre **1 dado** y **2 dados** antes o entre lanzamientos.
   - Si se cambia de 2 dados a 1 dado, oculta o elimina el segundo dado de la escena.
   - Si se cambia de 1 dado a 2 dados, añade el segundo dado con espacio suficiente para que no se superpongan al aparecer.
2. **Entorno 3D y físicas:**
   - Muestra una superficie base (mesa/tablero) con bordes o paredes invisibles/visibles para que los dados no salgan de la vista.
   - Aplica gravedad, colisiones y rebote realista entre dados y contra la superficie.
   - Al lanzar, aplica una fuerza hacia arriba/adelante y rotación aleatoria (torque) para que giren de forma natural.
3. **Disparadores de lanzamiento:**
   - Botón principal **"Lanzar"**.
   - Tocar la zona 3D (opcional si no se arrastra la cámara).
   - Agitar el teléfono (acelerómetro), con un umbral para evitar lanzamientos accidentales y un breve enfriamiento (cooldown) entre tiradas.
4. **Detección y visualización del resultado:**
   - Detecta cuándo cada dado activo se detiene por completo.
   - Calcula qué cara (1 a 6) queda hacia arriba en cada dado.
   - Muestra en pantalla:
     - El valor de cada dado por separado (por ejemplo: Dado 1: 4 | Dado 2: 6).
     - La **suma total** cuando haya 2 dados activos.
5. **Interfaz y experiencia de usuario:**
   - Interfaz minimalista, con botones grandes y contraste claro.
   - Evita menús complejos o pantallas saturadas.
   - Incluye un botón de **Reiniciar / Centrar** por si algún dado queda en una posición incómoda o atascado.

### Requisitos técnicos y de calidad

- Estructura el proyecto con código modular, limpio y fácil de mantener.
- Separa la lógica de físicas/detección de cara de la interfaz de usuario (UI).
- Evita errores al cambiar rápidamente entre 1 y 2 dados durante un lanzamiento.
- Asegura buen rendimiento en dispositivos Android de gama media.
- Documenta brevemente cómo compilar y probar la app en un dispositivo o emulador Android.

### Entregables esperados

1. Estructura de carpetas y archivos del proyecto.
2. Código completo y funcional de la escena 3D, control de dados, detección de caras y selector de 1 o 2 dados.
3. Instrucciones paso a paso para ejecutarlo y generar el APK de prueba en Android.
