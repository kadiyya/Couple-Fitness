package com.couplefitness.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/** Camera / gallery input for meal photos; delivers a JPEG scaled down to ~1024 px. */
class PhotoInput(val takePhoto: () -> Unit, val pickFromGallery: () -> Unit)

@Composable
fun rememberPhotoInput(onJpeg: (ByteArray) -> Unit): PhotoInput {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val deliver by rememberUpdatedState(onJpeg)
    val photoFile = remember { File(File(ctx.cacheDir, "meal_photos").apply { mkdirs() }, "meal.jpg") }
    fun handle(uri: Uri?) {
        uri ?: return
        scope.launch {
            val jpeg = withContext(Dispatchers.IO) { runCatching { compressForAi(ctx, uri) }.getOrNull() }
            if (jpeg != null) deliver(jpeg) else Toast.makeText(ctx, "Fotoğraf okunamadı", Toast.LENGTH_SHORT).show()
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) handle(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", photoFile))
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { handle(it) }
    return remember {
        PhotoInput(
            takePhoto = {
                try { camera.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", photoFile)) }
                catch (e: ActivityNotFoundException) { Toast.makeText(ctx, "Kamera uygulaması yok", Toast.LENGTH_SHORT).show() }
            },
            pickFromGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        )
    }
}

/** Decodes [uri] memory-safely and re-encodes it as a ≤1024 px JPEG (plenty for food recognition). */
fun compressForAi(ctx: Context, uri: Uri, maxSide: Int = 1024): ByteArray? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val bmp = ctx.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val scale = maxSide.toFloat() / maxOf(bmp.width, bmp.height)
    val out = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
    return ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
}

/**
 * Shows the system "Sign in with Google" sheet and returns a Google ID token, or null if the user cancelled.
 * Throws [IllegalStateException] with a Turkish message on other failures.
 */
suspend fun requestGoogleIdToken(ctx: Context, webClientId: String): String? {
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
        .build()
    return try {
        val cred = CredentialManager.create(ctx).getCredential(ctx, request).credential
        if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            GoogleIdTokenCredential.createFrom(cred.data).idToken
        } else throw IllegalStateException("Beklenmeyen giriş türü")
    } catch (e: GetCredentialCancellationException) {
        null
    } catch (e: NoCredentialException) {
        throw IllegalStateException("Bu cihazda Google hesabı bulunamadı.")
    } catch (e: GetCredentialException) {
        throw IllegalStateException("Google girişi başarısız: ${e.message}")
    }
}

/** Decodes a JPEG for a chat thumbnail. */
fun decodeThumb(jpeg: ByteArray): Bitmap? = runCatching { BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) }.getOrNull()
