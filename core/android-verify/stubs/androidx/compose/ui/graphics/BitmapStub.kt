package androidx.compose.ui.graphics

/** Compile-check stub: wrapping a platform bitmap is Android-only. Same signature as the real one. */
fun android.graphics.Bitmap.asImageBitmap(): ImageBitmap = error("needs a phone")

/** And so is making a brush of a platform shader. */
fun ShaderBrush(shader: android.graphics.Shader): ShaderBrush = error("needs a phone")
