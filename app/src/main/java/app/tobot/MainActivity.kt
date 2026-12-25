package app.tobot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.tobot.ui.Root
import app.tobot.ui.ToBotTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Jobs.keepAlive(this)
        setContent { ToBotTheme { Root() } }
    }

    override fun onResume() {
        super.onResume()
        MessengerListener.ensureRunning(this)
        LinkService.start(this)
        StatusNotice.refresh(this)
    }
}
