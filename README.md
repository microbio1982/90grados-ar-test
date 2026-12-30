# 90 Grados AR (Prototipo de prueba)

Proyecto nativo en **Kotlin + ARCore** listo para compilar el APK de prueba en **GitHub Actions** sin necesidad de computadora.

## Qué incluye
- Validación automática de **ARCore** y permisos de cámara.
- **Aviso de precisión** la primera vez (en español claro, sin el símbolo ±) + botón **`?`** para volverlo a abrir cuando se ocupe.
- Etiqueta fija discreta: `Estimado (puede variar 5 cm). No usar para cortes exactos.`
- Flujo simple en pasos con botón **Deshacer**.
- Cálculo offline de **Piso, Techo, Perímetro, Altura, Paredes Brutas, Descuentos (puertas/ventanas) y Paredes Netas**.

## Cómo sacar el APK
1. Descomprime este `.zip` y sube su contenido a un repositorio nuevo en GitHub (rama `main`).
2. Ve a la pestaña **Actions** en GitHub y espera a que termine **Build AR Debug APK**.
3. Descarga el artefacto `90grados-ar-prueba` (`.apk`), instálalo en tu celular y pruébalo.
