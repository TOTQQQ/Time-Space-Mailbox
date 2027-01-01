package com.timespace.mailbox;

import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.timespace.mailbox.databinding.ActivityLoginBinding;
import com.timespace.mailbox.databinding.DialogServerBinding;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** 成员 E：登录 / 注册页，支持运行时切换服务端地址。 */
public final class LoginActivity extends AppCompatActivity {
    public static final String EXTRA_EXPIRED = "sessionExpired";
    private ActivityLoginBinding binding;
    private SessionManager session;
    private AuthApi api;
    private Call<ApiResponse<AuthApi.Account>> request;
    private boolean registering;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        session = SessionManager.get(this);
        api = RetrofitClient.get(this).create(AuthApi.class);
        if (!session.token().isEmpty()) {
            enter();
            return;
        }
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.mode.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) setRegistering(checkedId == R.id.tab_register);
        });
        setRegistering(false);
        binding.submit.setOnClickListener(v -> submit());
        binding.server.setOnClickListener(v -> editServer());
        updateServerLabel();
        if (getIntent().getBooleanExtra(EXTRA_EXPIRED, false)) showHint("登录状态已失效，请重新登录");
    }

    private void setRegistering(boolean value) {
        registering = value;
        binding.submit.setText(value ? "注册并登录" : "登录");
        binding.passwordField.setHelperText(value ? "6~20 位字符" : null);
        binding.passwordConfirmField.setVisibility(value ? android.view.View.VISIBLE : android.view.View.GONE);
        if (!value) binding.passwordConfirm.setText("");
        showHint(null);
    }

    private void submit() {
        if (request != null) return;
        String username = text(binding.username);
        String password = text(binding.password);
        if (username.length() < 3 || username.length() > 20) {
            showHint("用户名长度需为 3~20 个字符");
            return;
        }
        if (password.isEmpty()) {
            showHint("请输入密码");
            return;
        }
        if (registering && (password.length() < 6 || password.length() > 20)) {
            showHint("密码长度需为 6~20 个字符");
            return;
        }
        String confirm = text(binding.passwordConfirm);
        if (registering && !password.equals(confirm)) {
            binding.passwordConfirmField.setError("两次输入的密码不一致");
            binding.passwordConfirm.requestFocus();
            return;
        }
        binding.passwordConfirmField.setError(null);
        showHint(null);
        setBusy(true);
        AuthApi.Credentials body = new AuthApi.Credentials(username, password);
        request = registering ? api.register(body) : api.login(body);
        request.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<AuthApi.Account>> call,
                                             Response<ApiResponse<AuthApi.Account>> response) {
                request = null;
                if (isFinishing()) return;
                setBusy(false);
                ApiResponse<AuthApi.Account> reply = response.body();
                if (reply != null && reply.isSuccess() && reply.data != null
                        && reply.data.token != null && !reply.data.token.isEmpty()) {
                    AuthApi.Account account = reply.data;
                    session.save(account.token, account.userId, account.username, account.birthday,
                            Boolean.TRUE.equals(account.isDemoAccount));
                    enter();
                    return;
                }
                showHint(reply != null && reply.message != null && !reply.message.isEmpty()
                        ? reply.message : "服务端返回异常（HTTP " + response.code() + "）");
            }

            @Override public void onFailure(Call<ApiResponse<AuthApi.Account>> call, Throwable failure) {
                request = null;
                if (isFinishing()) return;
                setBusy(false);
                showHint(offline(failure)
                        ? "无法连接 " + session.serverUrl() + "，请确认服务已启动、地址正确"
                        : "请求失败，请检查网络后重试");
            }
        });
    }

    private void setBusy(boolean busy) {
        binding.submit.setEnabled(!busy);
        binding.username.setEnabled(!busy);
        binding.password.setEnabled(!busy);
        binding.passwordConfirm.setEnabled(!busy);
        binding.submit.setText(busy ? "请稍候…" : (registering ? "注册并登录" : "登录"));
    }

    private void showHint(String text) {
        binding.hint.setText(text == null ? "" : text);
    }

    private void editServer() {
        DialogServerBinding dialog = DialogServerBinding.inflate(getLayoutInflater());
        dialog.serverInput.setText(session.serverUrl());
        AlertDialog.Builder builder = new MaterialAlertDialogBuilder(this)
                .setTitle("服务器地址")
                .setView(dialog.getRoot())
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", null);
        AlertDialog alert = builder.create();
        alert.setOnShowListener(ignored -> alert.getButton(DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    try {
                        session.setServerUrl(text(dialog.serverInput));
                    } catch (RuntimeException invalid) {
                        dialog.serverField.setError("请输入形如 http://192.168.1.10:8080/ 的根地址");
                        return;
                    }
                    dialog.serverField.setError(null);
                    updateServerLabel();
                    alert.dismiss();
                }));
        alert.show();
    }

    private void updateServerLabel() {
        binding.server.setText("服务器：" + session.serverUrl());
    }

    private void enter() {
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    private static String text(android.widget.EditText field) {
        Editable value = field.getText();
        return value == null ? "" : value.toString().trim();
    }

    private static boolean offline(Throwable failure) {
        return failure instanceof ConnectException || failure instanceof SocketTimeoutException
                || failure instanceof NoRouteToHostException || failure instanceof UnknownHostException;
    }
}
