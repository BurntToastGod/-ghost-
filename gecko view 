class GhostActivity : AppCompatActivity() {
    private lateinit var runtime: GeckoRuntime
    private lateinit var geckoView: GeckoView
    private var session: GeckoSession? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        runtime = GeckoRuntime.getDefault(this) // or create with settings if you need private mode etc.

        geckoView = GeckoView(this)
        setContentView(geckoView)

        // Install / ensure the built-in extension
        runtime.webExtensionController
            .ensureBuiltIn(
                "resource://android/assets/ghost-extension/",
                "ghost-bridge@example.com"          // must match manifest
            )
            .accept({ extension ->
                extension?.setMessageDelegate(messageDelegate, "ghost")
            }, { e ->
                Log.e("Ghost", "Extension install failed", e)
            })

        val settings = GeckoSessionSettings.Builder()
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP)
            .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_DESKTOP)
            .userAgentOverride(UARotator.next())   // your rotating pool
            .build()

        session = GeckoSession(settings).apply {
            open(runtime)
            geckoView.setSession(this)
            loadUri("https://open.spotify.com")
        }
    }

    private val messageDelegate = object : WebExtension.MessageDelegate {
        override fun onMessage(
            nativeApp: String,
            message: Any,
            sender: WebExtension.MessageSender
        ): GeckoResult<Any>? {
            if (message is JSONObject) {
                when (message.optString("type")) {
                    "MEDIA_STATE" -> handleMediaState(message.getJSONObject("payload"))
                    // other types...
                }
            }
            return null
        }

        override fun onConnect(port: WebExtension.Port) {
            // Keep the port if you prefer port-based messaging
        }
    }
}