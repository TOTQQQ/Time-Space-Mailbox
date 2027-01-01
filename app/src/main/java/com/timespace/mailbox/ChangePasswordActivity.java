package com.timespace.mailbox;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.JsonObject;
import com.timespace.mailbox.databinding.ActivityChangePasswordBinding;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** 修改密码：校验原密码、新密码规则与两次一致性。 */
public final class ChangePasswordActivity extends AppCompatActivity {
    private ActivityChangePasswordBinding binding;
    private ProfileApi api;
    private Call<ApiResponse<JsonObject>> request;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityChangePasswordBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        api = RetrofitClient.get(this).create(ProfileApi.class);
        binding.back.setOnClickListener(v -> finish());
        binding.submit.setOnClickListener(v -> submit());
    }

    private static String text(Editable value) {
        return value == null ? "" : value.toString();
    }

    private void submit() {
        if (request != null) {
            Toast.makeText(this, "正在提交，请稍候", Toast.LENGTH_SHORT).show();
            return;
        }
        String oldPassword = text(binding.oldPassword.getText());
        String newPassword = text(binding.newPassword.getText());
        String confirm = text(binding.confirmPassword.getText());
        clearErrors();
        if (oldPassword.isEmpty()) {
            binding.oldField.setError("请输入原密码");
            return;
        }
        if (newPassword.length() < 6 || newPassword.length() > 20) {
            binding.newField.setError("新密码需为 6~20 位字符");
            return;
        }
        if (newPassword.equals(oldPassword)) {
            binding.newField.setError("新密码不能与原密码相同");
            return;
        }
        if (!newPassword.equals(confirm)) {
            binding.confirmField.setError("两次输入的新密码不一致");
            return;
        }
        setBusy(true);
        request = api.password(new ProfileApi.PasswordChange(oldPassword, newPassword));
        request.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<JsonObject>> call,
                                             Response<ApiResponse<JsonObject>> response) {
                request = null;
                ApiResponse<JsonObject> reply = response.body();
                if (reply != null && reply.isSuccess()) {
                    onChanged();
                    return;
                }
                setBusy(false);
                String message = reply != null && reply.message != null ? reply.message : "修改失败，请稍后重试";
                if (reply != null && "4010".equals(String.valueOf(reply.code))) {
                    binding.oldField.setError("原密码不正确");
                }
                Toast.makeText(ChangePasswordActivity.this, message, Toast.LENGTH_SHORT).show();
            }

            @Override public void onFailure(Call<ApiResponse<JsonObject>> call, Throwable failure) {
                request = null;
                setBusy(false);
                Toast.makeText(ChangePasswordActivity.this,
                        failure instanceof ConnectException || failure instanceof SocketTimeoutException
                                ? "无法连接服务器，请检查网络后重试" : "修改失败，请稍后重试",
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void onChanged() {
        setBusy(false);
        new MaterialAlertDialogBuilder(this)
                .setTitle("密码已修改")
                .setMessage("请使用新密码重新登录。")
                .setCancelable(false)
                .setPositiveButton("去登录", (dialog, which) -> {
                    SessionManager.get(this).logout();
                    startActivity(new Intent(this, LoginActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                    finish();
                })
                .show();
    }

    private void clearErrors() {
        binding.oldField.setError(null);
        binding.newField.setError(null);
        binding.confirmField.setError(null);
    }

    private void setBusy(boolean busy) {
        binding.submit.setEnabled(!busy);
        binding.submit.setText(busy ? "提交中…" : "确认修改");
        binding.oldPassword.setEnabled(!busy);
        binding.newPassword.setEnabled(!busy);
        binding.confirmPassword.setEnabled(!busy);
    }

    @Override protected void onDestroy() {
        if (request != null) request.cancel();
        request = null;
        binding = null;
        super.onDestroy();
    }
}
