package dev.confusionengine.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.confusionengine.app.ui.ConfusionEngineScreen
import dev.confusionengine.app.ui.ConfusionEngineTheme
import dev.confusionengine.app.ui.ConfusionEngineViewModel

class MainActivity : ComponentActivity() {

    private val legacyStoragePermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // API 26-28 still need the old permission to write Pictures/ConfusionEngine.
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            legacyStoragePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }

        setContent {
            ConfusionEngineTheme {
                val viewModel: ConfusionEngineViewModel = viewModel()
                ConfusionEngineScreen(viewModel)
            }
        }
    }
}
