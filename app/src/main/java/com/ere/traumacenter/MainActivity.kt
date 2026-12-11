package com.ere.traumacenter

import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {
    private val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
    private val prefs by lazy { getSharedPreferences("ere_app", MODE_PRIVATE) }
    private lateinit var root: LinearLayout
    private var nickname = ""
    private var isAdmin = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nickname = prefs.getString("nickname", "") ?: ""
        isAdmin = prefs.getBoolean("admin", false)
        showHome()
    }

    private fun baseUrl() = BuildConfig.SUPABASE_URL.trimEnd('/')
    private fun configured() = !BuildConfig.SUPABASE_URL.contains("YOUR_PROJECT") &&
        !BuildConfig.SUPABASE_ANON_KEY.contains("YOUR_SUPABASE")
    private fun request(path: String, body: JSONObject? = null, method: String = "POST", callback: (String?, String?) -> Unit) {
        if (!configured()) { callback(null, "Supabase 주소와 anon key 설정이 필요합니다. README를 확인해 주세요."); return }
        val b = Request.Builder().url(baseUrl() + path)
            .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer " + BuildConfig.SUPABASE_ANON_KEY)
        val reqBody = body?.toString()?.toRequestBody("application/json".toMediaType())
        when (method) {
            "GET" -> b.get()
            "POST" -> b.post(reqBody ?: ByteArray(0).toRequestBody(null))
            "PATCH" -> b.patch(reqBody ?: ByteArray(0).toRequestBody(null))
        }
        client.newCall(b.build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = runOnUiThread { callback(null, e.message ?: "통신 오류") }
            override fun onResponse(call: Call, response: Response) {
                val text = response.body?.string().orEmpty()
                runOnUiThread { if (response.isSuccessful) callback(text, null) else callback(null, text.ifBlank { "요청 실패: ${response.code}" }) }
            }
        })
    }

    private fun setup(title: String) {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 24)
            setBackgroundColor(0xFFF5F7FA.toInt())
        }
        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
        val heading = TextView(this).apply {
            text = title; textSize = 24f; setTextColor(0xFF173454.toInt())
            gravity = Gravity.CENTER; setPadding(0, 12, 0, 22)
        }
        root.addView(heading)
    }
    private fun text(value: String, size: Float = 16f) {
        root.addView(TextView(this).apply { text = value; textSize = size; setTextColor(0xFF263445.toInt()); setPadding(0, 8, 0, 8) })
    }
    private fun field(hint: String): EditText {
        val e = EditText(this).apply { this.hint = hint; textSize = 16f; singleLine = true }
        root.addView(e, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8 })
        return e
    }
    private fun button(label: String, action: () -> Unit) {
        root.addView(Button(this).apply { text = label; setOnClickListener { action() } },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 7 })
    }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun showHome() {
        if (nickname.isBlank()) { showJoin(); return }
        setup("에레 중층외상센터")
        text("환영합니다, $nickname 님")
        button("요일별 레이드 일정") { loadSchedules("raid") }
        button("시간별 어비스 보스 일정") { loadSchedules("abyss") }
        if (isAdmin) button("관리자 일정 등록") { showAdminSchedule() }
        button("로그아웃") { prefs.edit().clear().apply(); nickname = ""; isAdmin = false; showJoin() }
    }
    private fun showJoin() {
        setup("에레 중층외상센터")
        text("닉네임과 레기온 가입 코드를 입력해 주세요.")
        val nick = field("캐릭터 닉네임")
        val code = field("가입 코드")
        button("회원가입") {
            val n = nick.text.toString().trim()
            if (n.isBlank() || code.text.toString().isBlank()) { toast("닉네임과 가입 코드를 입력해 주세요."); return@button }
            request("/rest/v1/rpc/legion_app_register", JSONObject().put("p_nickname", n).put("p_invite_code", code.text.toString())) { result, err ->
                if (err != null) toast(err) else { nickname = n; isAdmin = false; prefs.edit().putString("nickname", n).putBoolean("admin", false).apply(); showHome() }
            }
        }
        text("관리자이신가요?")
        val adminNick = field("관리자 닉네임")
        val adminCode = field("관리자 인증 코드")
        button("관리자 로그인") {
            val n = adminNick.text.toString().trim()
            request("/rest/v1/rpc/legion_app_admin_login", JSONObject().put("p_nickname", n).put("p_admin_code", adminCode.text.toString())) { result, err ->
                if (err != null) toast(err) else if (result?.trim() == "true") {
                    nickname = n; isAdmin = true; prefs.edit().putString("nickname", n).putBoolean("admin", true).apply(); showHome()
                } else toast("관리자 인증에 실패했습니다.")
            }
        }
    }
    private fun loadSchedules(kind: String) {
        val label = if (kind == "raid") "요일별 레이드 일정" else "시간별 어비스 보스 일정"
        request("/rest/v1/legion_app_schedules?select=*&kind=eq.$kind&order=event_time.asc", method = "GET") { result, err ->
            if (err != null) { toast(err); return@request }
            setup(label)
            button("← 홈으로") { showHome() }
            val arr = JSONArray(result)
            if (arr.length() == 0) text("등록된 일정이 없습니다.")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val day = if (o.isNull("day_of_week")) "" else " · ${listOf("월","화","수","목","금","토","일")[o.getInt("day_of_week")-1]}요일"
                text("${o.optString("event_time").take(5)}$day\n${o.optString("title")}", 18f)
            }
        }
    }
    private fun showAdminSchedule() {
        setup("관리자 일정 등록")
        button("← 홈으로") { showHome() }
        val type = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("요일별 레이드", "매일 어비스 보스"))
        }
        root.addView(type)
        val title = field("레이드 또는 보스 이름")
        val day = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("월요일","화요일","수요일","목요일","금요일","토요일","일요일")) }
        root.addView(day)
        val time = field("시간 (예: 21:30)")
        val adminCode = field("관리자 인증 코드")
        button("일정 저장") {
            val abyss = type.selectedItemPosition == 1
            val t = time.text.toString().trim()
            if (title.text.isBlank() || !t.matches(Regex("\\d{2}:\\d{2}"))) { toast("이름과 HH:mm 형식의 시간을 입력해 주세요."); return@button }
            val body = JSONObject().put("p_admin_code", adminCode.text.toString()).put("p_id", JSONObject.NULL)
                .put("p_kind", if (abyss) "abyss" else "raid").put("p_title", title.text.toString())
                .put("p_day_of_week", if (abyss) JSONObject.NULL else day.selectedItemPosition + 1)
                .put("p_event_time", t + ":00").put("p_repeat_daily", abyss)
            request("/rest/v1/rpc/legion_app_save_schedule", body) { _, err ->
                if (err != null) toast(err) else { toast("일정을 저장했습니다."); showHome() }
            }
        }
    }
}
