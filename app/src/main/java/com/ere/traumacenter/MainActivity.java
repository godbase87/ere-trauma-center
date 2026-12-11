
package com.ere.traumacenter;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

public class MainActivity extends AppCompatActivity {

    private LinearLayout root;
    private String nickname = "";
    private boolean isAdmin = false;
    private android.content.SharedPreferences prefs;
    private final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    private void api(String path, String method,
                     JSONObject data, ApiCallback callback) {
        executor.execute(() -> {
            HttpURLConnection c = null;
            try {
                String base = BuildConfig.SUPABASE_URL;
                if (base.contains("YOUR_PROJECT")) {
                    runOnUiThread(() -> callback.done(null,
                            "Supabase 설정이 필요합니다."));
                    return;
                }

                c = (HttpURLConnection)
                        new URL(base + path).openConnection();
                c.setRequestMethod(method);
                c.setConnectTimeout(15000);
                c.setReadTimeout(15000);
                c.setRequestProperty("apikey",
                        BuildConfig.SUPABASE_ANON_KEY);
                c.setRequestProperty("Authorization",
                        "Bearer " + BuildConfig.SUPABASE_ANON_KEY);
                c.setRequestProperty("Content-Type",
                        "application/json");

                if (data != null) {
                    c.setDoOutput(true);
                    try (OutputStream out = c.getOutputStream()) {
                        out.write(data.toString()
                                .getBytes(StandardCharsets.UTF_8));
                    }
                }

                int status = c.getResponseCode();
                InputStream stream = status >= 200 && status < 300
                        ? c.getInputStream() : c.getErrorStream();
                StringBuilder result = new StringBuilder();

                if (stream != null) {
                    BufferedReader reader = new BufferedReader(
                            new InputStreamReader(stream));
                    String line;
                    while ((line = reader.readLine()) != null)
                        result.append(line);
                    reader.close();
                }

                String answer = result.toString();
                runOnUiThread(() -> {
                    if (status >= 200 && status < 300)
                        callback.done(answer, null);
                    else callback.done(null, answer);
                });

            } catch (Exception e) {
                runOnUiThread(() ->
                        callback.done(null, e.getMessage()));
            } finally {
                if (c != null) c.disconnect();
            }
        });
    }

    interface ApiCallback {
        void done(String result, String error);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("ere_app", MODE_PRIVATE);
        nickname = prefs.getString("nickname", "");
        isAdmin = prefs.getBoolean("admin", false);
        showHome();
    }

    private void page(String title) {
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(25, 25, 25, 25);
        root.setBackgroundColor(0xFFF4F6F9);

        TextView heading = new TextView(this);
        heading.setText(title);
        heading.setTextSize(25);
        heading.setTextColor(0xFF173454);
        heading.setGravity(Gravity.CENTER);
        heading.setPadding(0, 20, 0, 25);

        root.addView(heading);
        scroll.addView(root);
        setContentView(scroll);
    }

    private void label(String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(17);
        t.setTextColor(0xFF263445);
        t.setPadding(0, 10, 0, 10);
        root.addView(t);
    }

    private EditText input(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        root.addView(e);
        return e;
    }

    private void button(String title, Runnable action) {
        Button b = new Button(this);
        b.setText(title);
        b.setOnClickListener(v -> action.run());
        root.addView(b);
    }

    private void msg(String value) {
        Toast.makeText(this, value, Toast.LENGTH_LONG).show();
    }

    private void showHome() {
        if (nickname.isEmpty()) {
            showJoin();
            return;
        }

        page("에레 중층외상센터");
        label("환영합니다, " + nickname + " 님");

        button("요일별 레이드 일정",
                () -> loadSchedules("raid"));

        button("시간별 어비스 보스 일정",
                () -> loadSchedules("abyss"));

        if (isAdmin)
            button("관리자 일정 등록", this::showAdmin);

        button("로그아웃", () -> {
            prefs.edit().clear().apply();
            nickname = "";
            isAdmin = false;
            showJoin();
        });
    }

    private void showJoin() {
        page("에레 중층외상센터");
        label("회원가입");

        EditText nick = input("캐릭터 닉네임");
        EditText code = input("가입 코드");

        button("회원가입", () -> {
            String n = nick.getText().toString().trim();
            String k = code.getText().toString().trim();

            if (n.isEmpty() || k.isEmpty()) {
                msg("닉네임과 가입 코드를 입력하세요.");
                return;
            }

            try {
                JSONObject body = new JSONObject();
                body.put("p_nickname", n);
                body.put("p_invite_code", k);

                api("/rest/v1/rpc/legion_app_register",
                        "POST", body, (r, e) -> {
                    if (e != null) msg(e);
                    else {
                        nickname = n;
                        isAdmin = false;
                        prefs.edit()
                                .putString("nickname", n)
                                .putBoolean("admin", false)
                                .apply();
                        showHome();
                    }
                });
            } catch (Exception e) {
                msg(e.getMessage());
            }
        });

        label("관리자 로그인");

        EditText adminNick = input("관리자 닉네임");
        EditText adminCode = input("관리자 인증 코드");

        button("관리자 로그인", () -> {
            try {
                JSONObject body = new JSONObject();
                body.put("p_nickname",
                        adminNick.getText().toString().trim());
                body.put("p_admin_code",
                        adminCode.getText().toString().trim());

                api("/rest/v1/rpc/legion_app_admin_login",
                        "POST", body, (r, e) -> {
                    if (e != null) msg(e);
                    else if ("true".equalsIgnoreCase(r.trim())) {
                        nickname = adminNick.getText().toString().trim();
                        isAdmin = true;
                        prefs.edit()
                                .putString("nickname", nickname)
                                .putBoolean("admin", true)
                                .apply();
                        showHome();
                    } else msg("관리자 인증 실패");
                });
            } catch (Exception e) {
                msg(e.getMessage());
            }
        });
    }

    private void loadSchedules(String kind) {
        String title = kind.equals("raid")
                ? "요일별 레이드 일정"
                : "시간별 어비스 보스 일정";

        api("/rest/v1/legion_app_schedules?select=*&kind=eq."
                + kind + "&order=event_time.asc",
                "GET", null, (result, error) -> {

            if (error != null) {
                msg(error);
                return;
            }

            page(title);
            button("홈으로", this::showHome);

            try {
                JSONArray arr = new JSONArray(result);
                String[] days = {
                    "월", "화", "수", "목", "금", "토", "일"
                };

                if (arr.length() == 0)
                    label("등록된 일정이 없습니다.");

                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.getJSONObject(i);
                    String time = item.optString("event_time");
                    if (time.length() >= 5)
                        time = time.substring(0, 5);

                    String day = "";
                    if (!item.isNull("day_of_week")) {
                        day = " · " +
                            days[item.getInt("day_of_week") - 1]
                            + "요일";
                    }

                    label(time + day + "\n"
                            + item.optString("title"));
                }
            } catch (Exception e) {
                msg("일정 데이터를 읽지 못했습니다.");
            }
        });
    }

    private void showAdmin() {
        page("관리자 일정 등록");
        button("홈으로", this::showHome);

        Spinner type = new Spinner(this);
        type.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{"요일별 레이드", "매일 어비스 보스"}));
        root.addView(type);

        EditText title = input("레이드 또는 보스 이름");

        Spinner day = new Spinner(this);
        day.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{"월요일", "화요일", "수요일",
                        "목요일", "금요일", "토요일", "일요일"}));
        root.addView(day);

        EditText time = input("시간 (예: 21:30)");
        EditText adminCode = input("관리자 인증 코드");

        button("일정 저장", () -> {
            boolean abyss = type.getSelectedItemPosition() == 1;
            String t = time.getText().toString().trim();

            if (title.getText().toString().trim().isEmpty()
                    || !t.matches("\\d{2}:\\d{2}")) {
                msg("이름과 시간을 확인하세요.");
                return;
            }

            try {
                JSONObject body = new JSONObject();
                body.put("p_admin_code",
                        adminCode.getText().toString().trim());
                body.put("p_id", JSONObject.NULL);
                body.put("p_kind", abyss ? "abyss" : "raid");
                body.put("p_title",
                        title.getText().toString().trim());
                body.put("p_day_of_week",
                        abyss ? JSONObject.NULL
                                : day.getSelectedItemPosition() + 1);
                body.put("p_event_time", t + ":00");
                body.put("p_repeat_daily", abyss);

                api("/rest/v1/rpc/legion_app_save_schedule",
                        "POST", body, (r, e) -> {
                    if (e != null) msg(e);
                    else {
                        msg("일정 저장 완료");
                        showHome();
                    }
                });
            } catch (Exception e) {
                msg(e.getMessage());
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }
}
  
