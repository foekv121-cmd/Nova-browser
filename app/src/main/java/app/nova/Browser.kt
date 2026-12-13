package app.nova

import android.content.Context
import androidx.compose.runtime.*
import org.mozilla.geckoview.*

const val HOME = "https://duckduckgo.com/"

class Tab(val private: Boolean) {
    val session = GeckoSession(GeckoSessionSettings.Builder().usePrivateMode(private).build())
    var url by mutableStateOf("")
    var title by mutableStateOf("New tab")
    var back by mutableStateOf(false)
    var forward by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var secure by mutableStateOf(false)
    var blocked by mutableIntStateOf(0)
}

object Browser {
    private var instance: GeckoRuntime? = null
    val tabs = mutableStateListOf<Tab>()
    var current by mutableStateOf<Tab?>(null)

    fun runtime(context: Context): GeckoRuntime = instance ?: GeckoRuntime.create(
        context.applicationContext,
        GeckoRuntimeSettings.Builder().contentBlocking(
            ContentBlocking.Settings.Builder()
                .antiTracking(ContentBlocking.AntiTracking.STRICT)
                .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS)
                .build()
        ).build()
    ).also { instance = it }

    private fun create(private: Boolean): Tab {
        val tab = Tab(private)
        tab.session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession, url: String?,
                perms: List<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) { tab.url = url.orEmpty() }
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) { tab.back = canGoBack }
            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) { tab.forward = canGoForward }
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
                val child = create(tab.private)
                tabs.add(child)
                current = child
                return GeckoResult.fromValue(child.session)
            }
        }
        tab.session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) { tab.loading = true; tab.blocked = 0 }
            override fun onPageStop(session: GeckoSession, success: Boolean) { tab.loading = false }
            override fun onSecurityChange(session: GeckoSession, info: GeckoSession.ProgressDelegate.SecurityInformation) {
                tab.secure = info.isSecure
            }
        }
        tab.session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) { tab.title = title ?: tab.url }
        }
        tab.session.contentBlockingDelegate = object : ContentBlocking.Delegate {
            override fun onContentBlocked(session: GeckoSession, event: ContentBlocking.BlockEvent) { tab.blocked++ }
        }
        return tab
    }

    fun open(context: Context, url: String = HOME, private: Boolean = false) {
        val tab = create(private)
        tab.session.open(runtime(context))
        tab.session.loadUri(url)
        tabs.add(tab)
        current = tab
    }

    fun close(context: Context, tab: Tab) {
        tabs.remove(tab)
        if (current == tab) current = tabs.lastOrNull()
        tab.session.close()
        if (tabs.isEmpty()) open(context)
    }

    fun toUrl(input: String): String {
        val text = input.trim()
        return when {
            text.startsWith("http://") || text.startsWith("https://") -> text
            '.' in text && ' ' !in text -> "https://$text"
            else -> "$HOME?q=" + android.net.Uri.encode(text)
        }
    }
}
