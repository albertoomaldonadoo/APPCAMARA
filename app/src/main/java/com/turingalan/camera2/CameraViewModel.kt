package com.turingalan.camera2

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraSelector.DEFAULT_BACK_CAMERA
import androidx.camera.core.CameraSelector.DEFAULT_FRONT_CAMERA
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Locale

class CameraViewModel(): ViewModel() {

    private val _surfaceRequest = MutableStateFlow<SurfaceRequest?>(null)
    val surfaceRequest: StateFlow<SurfaceRequest?>
        get() = _surfaceRequest.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(false)
    val isFrontCamera: StateFlow<Boolean>
        get() = _isFrontCamera.asStateFlow()

    private val cameraPreviewUseCase = Preview.Builder().build().apply {
        setSurfaceProvider {
                newSurfaceRequest -> _surfaceRequest.value = newSurfaceRequest
        }
    }

    private val imageCaptureUseCase = ImageCapture.Builder().build()

    private var processCameraProvider: ProcessCameraProvider? = null
    private var lifecycleOwner: LifecycleOwner? = null

    suspend fun bindToCamera(context: Context, lifecycleOwner: LifecycleOwner) {
        this.lifecycleOwner = lifecycleOwner
        processCameraProvider = ProcessCameraProvider.awaitInstance(context)

        val cameraSelector = if (_isFrontCamera.value) DEFAULT_FRONT_CAMERA else DEFAULT_BACK_CAMERA

        processCameraProvider?.bindToLifecycle(
            lifecycleOwner = lifecycleOwner,
            cameraSelector,
            cameraPreviewUseCase,
            imageCaptureUseCase
        )

        try {
            awaitCancellation()
        }
        finally {
            processCameraProvider?.unbindAll()
        }
    }

    fun switchCamera() {
        _isFrontCamera.value = !_isFrontCamera.value

        processCameraProvider?.unbindAll()

        val cameraSelector = if (_isFrontCamera.value) DEFAULT_FRONT_CAMERA else DEFAULT_BACK_CAMERA

        lifecycleOwner?.let {
            processCameraProvider?.bindToLifecycle(
                lifecycleOwner = it,
                cameraSelector,
                cameraPreviewUseCase,
                imageCaptureUseCase
            )
        }
    }

    fun takePhoto(context: Context) {
        val name = SimpleDateFormat("yyyy-MM-dd-HH-mm-ss-SSS", Locale.US).format(System.currentTimeMillis())

        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Camera2")
            }
        }

        val outputOptions = ImageCapture.OutputFileOptions
            .Builder(
                context.contentResolver,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            )
            .build()

        imageCaptureUseCase.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    Log.d("CameraViewModel", "Foto guardada en: ${outputFileResults.savedUri}")
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e("CameraViewModel", "Error al capturar foto", exception)
                }
            }
        )
    }
}