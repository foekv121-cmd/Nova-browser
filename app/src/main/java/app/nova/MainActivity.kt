package app.nova

import android.app.AlertDialog
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.viewinterop.AndroidView
import org.mozilla.geckoview.*

private const val UBLOCK = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("nova", MODE_PRIVATE) }
    private val extensions get() = Browser.runtime(this).webExtensionController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extensions.promptDelegate = object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension, permissions: Array<String>,
                origins: Array<String>, dataCollectionPermissions: Array<String>
            ): GeckoResult<WebExtension.PermissionPromptResponse> {
                val result = GeckoResult<WebExtension.PermissionPromptResponse>()
                fun answer(ok: Boolean) { result.complete(WebExtension.PermissionPromptResponse(ok, false, false)) }
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Install ${extension.metaData?.name ?: extension.id}?")
                    .setMessage((permissions + origins + dataCollectionPermissions).joinToString("\n"))
                    .setPositiveButton("Install") { _, _ -> answer(true) }
                    .setNegativeButton("Cancel") { _, _ -> answer(false) }
                    .setOnCancelListener { answer(false) }
                    .show()
                return result
            }
        }
        if (Browser.tabs.isEmpty()) {
            val saved = prefs.getString("session", "").orEmpty().lines().filter { it.isNotBlank() }
            if (saved.isEmpty()) Browser.open(this) else saved.forEach { Browser.open(this, it) }
        }
        setContent {
            MaterialTheme(if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface { Screen() }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        prefs.edit().putString("session",
            Browser.tabs.filter { !it.private }.joinToString("\n") { it.url }).apply()
    }

    @Composable
    private fun Screen() {
        val tab = Browser.current ?: return
        var address by remember(tab, tab.url) { mutableStateOf(tab.url) }
        BackHandler(tab.back) { tab.session.goBack() }
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            OutlinedTextField(
                value = address, onValueChange = { address = it }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp()),
                label = {
                    Text((if (tab.private) "Private · " else "") +
                        (if (tab.secure) "Secure" else "Not secure") + " · ${tab.blocked} blocked")
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { tab.session.loadUri(Browser.toUrl(address)) })
            )
            if (tab.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { GeckoView(it) },
                update = { if (it.session != tab.session) { it.releaseSession(); it.setSession(tab.session) } },
                onRelease = { it.releaseSession() }
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton({ tab.session.goBack() }, enabled = tab.back) { Text("◀") }
                TextButton({ tab.session.goForward() }, enabled = tab.forward) { Text("▶") }
                TextButton({ if (tab.loading) tab.session.stop() else tab.session.reload() }) {
                    Text(if (tab.loading) "✕" else "⟳")
                }
                TextButton({ tab.session.loadUri(HOME) }) { Text("⌂") }
                TextButton({ showTabs() }) { Text("▢ ${Browser.tabs.size}") }
                TextButton({ showMenu() }) { Text("⋮") }
            }
        }
    }

    private fun Int.dp() = androidx.compose.ui.unit.Dp(toFloat())

    private fun choose(title: String, items: List<String>, onPick: (Int) -> Unit) {
        AlertDialog.Builder(this).setTitle(title)
            .setItems(items.toTypedArray()) { _, i -> onPick(i) }.show()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private fun showTabs() {
        val tabs = Browser.tabs.toList()
        choose("Tabs", listOf("+ New tab", "+ Private tab", "Close current tab") + tabs.map { it.title }) {
            when (it) {
                0 -> Browser.open(this)
                1 -> Browser.open(this, private = true)
                2 -> Browser.current?.let { t -> Browser.close(this, t) }
                else -> Browser.current = tabs[it - 3]
            }
        }
    }

    private fun showMenu() = choose("NOVA",
        listOf("Bookmark page", "Bookmarks", "Install uBlock Origin", "Extensions", "Clear browsing data", "Install from link")) {
        val marks = prefs.getStringSet("bookmarks", emptySet()).orEmpty()
        when (it) {
            0 -> Browser.current?.let { t ->
                prefs.edit().putStringSet("bookmarks", marks + t.url).apply()
                toast("Bookmarked")
            }
            1 -> marks.sorted().let { list ->
                choose("Bookmarks", list) { i -> Browser.current?.session?.loadUri(list[i]) }
            }
            2 -> extensions.install(UBLOCK).accept(
                { toast("Extension installed") }, { e -> toast("Install failed: ${e?.message}") })
            3 -> showExtensions()
            5 -> installFromLink()
            4 -> Browser.runtime(this).storageController
                .clearData(StorageController.ClearFlags.ALL)
                .accept({ toast("Data cleared") }, { toast("Could not clear data") })
        }
    }

    private fun installFromLink() { val box = android.widget.EditText(this); AlertDialog.Builder(this).setTitle("Link to signed .xpi").setView(box).setPositiveButton("Install") { _, _ -> extensions.install(box.text.toString().trim()).accept({ toast("Extension installed") }, { e -> toast("Install failed: ${e?.message}") }) }.show() }
    private fun showExtensions() {
        extensions.list().accept({ result ->
            val list = result.orEmpty()
            if (list.isEmpty()) toast("No extensions installed")
            else choose("Extensions", list.map {
                (it.metaData?.name ?: it.id) + if (it.metaData?.enabled == true) " (on)" else " (off)"
            }) { i ->
                val ext = list[i]
                val on = ext.metaData?.enabled == true
                choose("Extension", listOf(if (on) "Disable" else "Enable", "Remove")) { action ->
                    val source = WebExtensionController.EnableSource.USER
                    when {
                        action == 1 -> extensions.uninstall(ext)
                        on -> extensions.disable(ext, source)
                        else -> extensions.enable(ext, source)
                    }
                }
            }
        }, { toast("Could not list extensions") })
    }
}
