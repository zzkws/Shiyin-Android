package app.shiyin.vow

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.shiyin.vow.ui.ShiyinApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: ShiyinModel by viewModels()
    private val open = registerForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(model::importFile)
    }
    private val save = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val uri = it.data?.data.takeIf { _ -> it.resultCode == RESULT_OK }
        if (uri != null && model.awaitingSave == null) {
            model.problem("请重新保存", "系统关闭了此前的导出操作。请返回誓言簿，再次选择保存位置。")
        } else model.saveResult(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { ShiyinApp(model) }
        // Android 8 immediately refocuses the first text field when the IME
        // finishes. Let the content frame take focus without editing the title.
        if (Build.VERSION.SDK_INT < 28) {
            findViewById<android.view.View>(android.R.id.content).isFocusableInTouchMode = true
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                for (effect in model.effects) {
                    try { handle(effect) }
                    catch (_: Exception) {
                        if (effect is Effect.Save) model.saveResult(null)
                        if (effect == Effect.AppSettings) model.problem("未能打开设置", "请从系统设置中的应用列表找到誓言印章。")
                        else model.problem("操作未完成", "系统未能完成操作，请稍后重试。")
                    }
                }
            }
        }
        lifecycleScope.launch(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - 24 * 3600 * 1000
            cacheDir.resolve("certificates").listFiles()?.filter { it.lastModified() < cutoff }
                ?.forEach { it.deleteRecursively() }
        }
        if (savedInstanceState == null) openIntent(intent)
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openIntent(intent)
    }
    private fun openIntent(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) intent.data?.let(model::importFile)
    }
    override fun onStart() { super.onStart(); model.onForeground(true) }
    override fun onStop() { model.onForeground(false); super.onStop() }

    private fun handle(effect: Effect) {
        when (effect) {
            Effect.AppSettings -> startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)))
            Effect.Import -> open.launch(arrayOf("text/html", "application/json", "text/plain", "application/octet-stream"))
            is Effect.Save -> save.launch(effect.file.saveIntent())
            is Effect.ShareFile -> {
                val uri = FileProvider.getUriForFile(this, "$packageName.export", effect.file)
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/html"
                    clipData = ClipData.newUri(contentResolver, "誓言凭证", uri)
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }, "发送凭证文件"))
            }
            is Effect.ShareText -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, effect.value)
            }, "分享"))
            is Effect.Copy -> {
                val clip = ClipData.newPlainText("誓言印章", effect.value)
                if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
                getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                if (model.panel == Panel.SHARE && effect.value == model.link) model.notice = effect.message
                if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, effect.message, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

