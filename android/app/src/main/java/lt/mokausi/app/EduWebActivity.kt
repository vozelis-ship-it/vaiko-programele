package lt.mokausi.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Message
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

/**
 * Mokymosi puslapiai (EDUKA, Oxford ir kt.) atidaromi PAČIOJE programėlėje, ne Chrome —
 * todėl Chrome ribojimai jų neliečia. Pramogų svetainės (YouTube ir pan.) čia neatidaromos.
 */
class EduWebActivity : Activity() {
    companion object {
        const val EXTRA_URL = "url"
        private val BLOCKED = listOf("youtube.com", "youtu.be", "tiktok.com", "facebook.com", "instagram.com", "netflix.com", "twitch.tv", "roblox.com")
        fun isBlocked(u: Uri): Boolean { val h = (u.host ?: "").lowercase(); return BLOCKED.any { h == it || h.endsWith(".$it") } }
        fun isWeb(u: Uri) = u.scheme == "http" || u.scheme == "https"

        /** Svetainės raktas prisijungimui: „www.eduka.lt“ → „eduka.lt“, „account.oup.com“ → „oup.com“. */
        fun siteOf(url: String?): String? {
            val h = (Uri.parse(url ?: return null).host ?: return null).lowercase().removePrefix("www.")
            val p = h.split('.'); if (p.size <= 2) return h
            val two = p.takeLast(2).joinToString(".")
            return if (p[p.size - 2].length <= 3 && p.last().length == 2 && p[p.size - 2] in listOf("co", "com", "org", "ac", "gov", "net", "edu")) p.takeLast(3).joinToString(".") else two
        }

        /**
         * Įterpiamas į kiekvieną puslapį. 1) Kai žmogus pats prisijungia — praneša vardą ir slaptažodį (MokausiLogin.save).
         * 2) Jei jau žinomi — įrašo juos į prisijungimo formą ir paspaudžia „Prisijungti“ (SUB=false → tik įrašo).
         * Palaiko ir dviejų žingsnių prisijungimą (pirma el. paštas, paskui slaptažodis).
         */
        private const val LOGIN_JS = """(function(U,P,SUB){
 if(window.__mkLogin)return;window.__mkLogin=1;
 var vis=function(e){var r=e.getBoundingClientRect();return r.width>0&&r.height>0&&getComputedStyle(e).visibility!='hidden'&&!e.disabled};
 var setv=function(e,v){var d=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value');try{e.focus()}catch(x){}d.set.call(e,v);e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}))};
 var ins=function(){return Array.prototype.filter.call(document.querySelectorAll('input'),vis)};
 var typ=function(e){return (e.getAttribute('type')||'text').toLowerCase()};
 var pwds=function(){return ins().filter(function(e){return typ(e)=='password'})};
 var userFor=function(p){var a=ins(),i=a.indexOf(p),u=null;for(var k=0;k<i;k++){var t=typ(a[k]);if(t=='text'||t=='email'||t=='tel')u=a[k]}return u};
 var LOGINPAGE=/login|log-in|signin|sign-in|sign_in|prisijung|auth|account|identifier|sso|connect/i;
 var USERRX=/user|e-?mail|login|vartotoj|pa[sš]t|ident/i;
 var userOnly=function(){if(!LOGINPAGE.test(location.href))return null;var c=ins().filter(function(e){var t=typ(e);return t=='email'||(t=='text'&&USERRX.test((e.name||'')+' '+(e.id||'')+' '+(e.getAttribute('autocomplete')||'')+' '+(e.placeholder||'')))});return c.length==1?c[0]:null};
 var capture=function(){try{var p=pwds();if(p.length==1&&p[0].value){var u=userFor(p[0]);MokausiLogin.save(u?u.value:'',p[0].value)}else if(!p.length){var u2=userOnly();if(u2&&u2.value)MokausiLogin.save(u2.value,'')}}catch(x){}};
 document.addEventListener('submit',capture,true);
 document.addEventListener('click',function(e){if(e.target.closest&&e.target.closest('button,input[type=submit],[role=button]'))capture()},true);
 document.addEventListener('keydown',function(e){if(e.key=='Enter')capture()},true);
 if(!U&&!P)return;
 var submitted=false;
 var press=function(el){if(!SUB||submitted)return;submitted=true;MokausiLogin.autoSubmitted();setTimeout(function(){
   var f=el.form,b=f&&f.querySelector('button[type=submit],input[type=submit],button:not([type])');
   if(!b)b=Array.prototype.filter.call(document.querySelectorAll('button,input[type=submit],[role=button]'),function(x){return vis(x)&&/prisijung|log ?in|sign ?in|next|toliau|continue|t[eę]sti|submit|enter/i.test(x.innerText||x.value||'')})[0];
   if(b)b.click();else if(f){if(f.requestSubmit)f.requestSubmit();else f.submit()}},500)};
 var n=0,t=setInterval(function(){if(++n>120){clearInterval(t);return}
   var p=pwds();
   if(p.length==1&&P){var e=p[0];if(e.__mk||e.value)return;e.__mk=1;var u=userFor(e);if(u&&U&&!u.value)setv(u,U);setv(e,P);press(e);return}
   if(!p.length&&U){var u3=userOnly();if(u3&&!u3.__mk&&!u3.value){u3.__mk=1;setv(u3,U);press(u3)}}
 },700);
})"""
    }

    /** Dabartinio puslapio svetainė (prisijungimams). */
    @Volatile private var curSite: String? = null
    /** Kada paskutinį kartą programėlė pati spaudė „Prisijungti“ — kad su blogu slaptažodžiu nesisuktų ratu. */
    @Volatile private var lastAuto = 0L

    private inner class LoginBridge {
        @JavascriptInterface fun save(user: String, pass: String) {
            val site = curSite ?: return
            if (user.isEmpty() && pass.isEmpty()) return
            if (Store.saveLogin(this@EduWebActivity, site, user.trim(), pass)) runOnUiThread {
                Toast.makeText(this@EduWebActivity, "🔑 Prisijungimas išsaugotas — kitą kartą prisijungs pats", Toast.LENGTH_LONG).show()
            }
        }
        @JavascriptInterface fun autoSubmitted() { lastAuto = System.currentTimeMillis() }
    }

    private fun injectLogin(view: WebView, url: String?) {
        val site = siteOf(url) ?: return
        curSite = site
        val saved = Store.login(this, site)
        val user = saved?.first ?: Store.loginUser(this, site)
        val pass = saved?.second ?: ""
        val sub = System.currentTimeMillis() - lastAuto > 60_000
        view.evaluateJavascript("$LOGIN_JS(${JSONObject.quote(user)},${JSONObject.quote(pass)},$sub);", null)
    }

    private lateinit var web: WebView
    private lateinit var root: FrameLayout
    private lateinit var title: TextView
    private lateinit var progress: ProgressBar
    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = { v: Int -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt() }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#4f46e5")); setPadding(dp(8), dp(6), dp(12), dp(6))
        }
        bar.addView(Button(this).apply {
            text = "← Į Mokausi"; textSize = 18f; isAllCaps = false; setTextColor(Color.parseColor("#4f46e5"))
            background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(14).toFloat() }
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { finish() }
        })
        title = TextView(this).apply {
            textSize = 16f; setTextColor(Color.WHITE); setPadding(dp(14), 0, 0, 0); maxLines = 1
        }
        bar.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        web = WebView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4)))
        col.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root = FrameLayout(this); root.addView(col)
        setContentView(root)

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)   // prisijungimas išlieka
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true; useWideViewPort = true
            builtInZoomControls = true; displayZoomControls = false
            setSupportMultipleWindows(true); javaScriptCanOpenWindowsAutomatically = true
            // Kai kurios svetainės neleidžia prisijungti „programėlės naršyklėje“ — prisistatome kaip įprastas Chrome
            userAgentString = userAgentString.replace("; wv)", ")").replace(" Version/4.0", "")
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean = handle(req.url)
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { curSite = siteOf(url) }
            override fun onPageFinished(view: WebView, url: String) { CookieManager.getInstance().flush(); injectLogin(view, url) }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, p: Int) { progress.progress = p; progress.visibility = if (p >= 100) View.GONE else View.VISIBLE }
            override fun onReceivedTitle(view: WebView, t: String?) { title.text = t ?: "" }
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                customView?.let { callback.onCustomViewHidden(); return }
                customView = view; customCallback = callback
                root.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
            override fun onHideCustomView() { exitFullscreen() }
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
                // Puslapio naujus langus (pvz. užduoties atidarymas) rodome tame pačiame lange
                val tmp = WebView(this@EduWebActivity)
                tmp.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                        if (!handle(r.url)) web.loadUrl(r.url.toString())
                        v.destroy(); return true
                    }
                }
                (resultMsg.obj as WebView.WebViewTransport).webView = tmp
                resultMsg.sendToTarget(); return true
            }
        }
        web.addJavascriptInterface(LoginBridge(), "MokausiLogin")   // automatinis prisijungimas
        val url = intent.getStringExtra(EXTRA_URL)
        if (savedInstanceState != null) web.restoreState(savedInstanceState) else if (url != null) web.loadUrl(url) else finish()
    }

    /** true = puslapis čia NEkraunamas. */
    private fun handle(u: Uri): Boolean {
        if (!isWeb(u)) {                       // mailto:, intent: ir pan. — atidarome sistemoje
            try { startActivity(Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) {}
            return true
        }
        if (isBlocked(u)) return true          // pramogos mokymosi lange neatidaromos
        return false
    }

    private fun exitFullscreen() {
        customView?.let { root.removeView(it) }
        customView = null; customCallback?.onCustomViewHidden(); customCallback = null
    }

    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); web.saveState(outState) }
    override fun onResume() { super.onResume(); web.onResume() }
    override fun onPause() { web.onPause(); CookieManager.getInstance().flush(); super.onPause() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            customView != null -> exitFullscreen()
            web.canGoBack() -> web.goBack()
            else -> finish()
        }
    }

    override fun onDestroy() { web.destroy(); super.onDestroy() }
}
