package com.example.widget

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.widget.ui.CalendarApp
import com.example.widget.ui.CalendarViewModel
import com.example.widget.ui.WidgetRequest
import com.example.widget.ui.theme.WidgetTheme
import com.example.widget.widget.FOCUS_DATE_EXTRA
import com.example.widget.widget.OPEN_IMPORT_EXTRA

class MainActivity : ComponentActivity() {

    private var widgetRequest by mutableStateOf(WidgetRequest())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // La app usa siempre un tema oscuro: forzamos iconos claros en las barras del sistema
        // aunque el dispositivo esté configurado en modo claro.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        if (savedInstanceState == null) {
            widgetRequest = parseRequest(intent)
        }
        setContent {
            WidgetTheme {
                val viewModel: CalendarViewModel = viewModel()
                CalendarApp(
                    viewModel = viewModel,
                    request = widgetRequest,
                    onRequestHandled = { widgetRequest = WidgetRequest() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        widgetRequest = parseRequest(intent)
    }

    private fun parseRequest(intent: Intent?): WidgetRequest {
        if (intent == null) return WidgetRequest()
        return WidgetRequest(
            openImport = intent.getBooleanExtra(OPEN_IMPORT_EXTRA, false),
            focusDate = intent.getStringExtra(FOCUS_DATE_EXTRA),
        )
    }
}
