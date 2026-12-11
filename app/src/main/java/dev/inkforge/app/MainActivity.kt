package dev.inkforge.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.inkforge.app.ui.InkForgeScreen
import dev.inkforge.app.ui.InkForgeTheme
import dev.inkforge.app.ui.InkForgeViewModel

class MainActivity : ComponentActivity() {

    private val legacyStoragePermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // API 26-28 still need the old permission to write Pictures/InkForge.
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            legacyStoragePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }

        setContent {
            InkForgeTheme {
                val viewModel: InkForgeViewModel = viewModel()
                InkForgeScreen(viewModel)
            }
        }
    }
}
