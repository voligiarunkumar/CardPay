package com.example.ui.scanner

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.atomic.AtomicBoolean

/**
 * On-device ML Kit QR decoder for both live CameraX frames and gallery-picked images.
 * Privacy note: decoded QR payloads are passed directly to callbacks and are never written to Logcat.
 */
object QrCodeImageDecoder {

    private fun createQrScanner(): BarcodeScanner {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        return BarcodeScanning.getClient(options)
    }

    fun decodeFromUri(
        context: Context,
        uri: Uri,
        onSuccess: (String) -> Unit,
        onFailure: (String) -> Unit
    ) {
        val inputImage = try {
            InputImage.fromFilePath(context, uri)
        } catch (_: Exception) {
            onFailure("Could not open the selected image. Choose a clear JPG or PNG QR image.")
            return
        }

        val scanner = createQrScanner()
        scanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                val rawValue = barcodes
                    .firstOrNull { !it.rawValue.isNullOrBlank() }
                    ?.rawValue
                if (rawValue != null) {
                    onSuccess(rawValue)
                } else {
                    onFailure("No readable QR code found in this image. Ensure the QR is clear, uncropped, and well-lit.")
                }
            }
            .addOnFailureListener {
                onFailure("Unable to decode the QR image. The QR code may be damaged or partially obscured.")
            }
            .addOnCompleteListener {
                scanner.close()
            }
    }
}

/**
 * CameraX ImageAnalysis.Analyzer that detects QR codes on-device with throttling.
 * Always closes every [ImageProxy] to avoid stalling the CameraX preview pipeline.
 */
class QrCodeFrameAnalyzer(
    private val debounceMillis: Long = 1800L,
    private val onQrDetected: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val scanner: BarcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
    )

    private val isProcessing = AtomicBoolean(false)
    @Volatile
    private var lastEmissionElapsedMs: Long = 0L

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null || !isProcessing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        if (nowElapsed - lastEmissionElapsedMs < debounceMillis) {
            isProcessing.set(false)
            imageProxy.close()
            return
        }

        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        scanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                val detected = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                if (detected != null) {
                    lastEmissionElapsedMs = SystemClock.elapsedRealtime()
                    onQrDetected(detected)
                }
            }
            .addOnCompleteListener {
                isProcessing.set(false)
                imageProxy.close()
            }
    }

    fun close() {
        scanner.close()
    }
}
