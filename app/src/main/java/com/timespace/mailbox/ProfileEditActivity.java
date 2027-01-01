package com.timespace.mailbox;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.bumptech.glide.Glide;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointBackward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.timespace.mailbox.databinding.ActivityProfileEditBinding;
import java.io.File;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** 个人资料编辑：头像、昵称、生日、签名与账号 ID。 */
public final class ProfileEditActivity extends AppCompatActivity {
    private static final DateTimeFormatter SERVER_DAY = DateTimeFormatter.ofPattern("uuuu-MM-dd");
    private static final DateTimeFormatter HUMAN_DAY = DateTimeFormatter.ofPattern("uuuu年M月d日");

    private ActivityProfileEditBinding binding;
    private ProfileApi api;
    private ProfileStore store;
    private Call<ApiResponse<ProfileApi.Profile>> request;
    private Call<ApiResponse<com.google.gson.JsonObject>> upload;
    private File avatarFile;
    private String initialNickname = "";
    private String initialSignature = "";
    private String initialBirthday = "";
    private String birthdayValue = "";
    private boolean saving;
    private boolean finishing;

    private final ActivityResultLauncher<PickVisualMediaRequest> picker =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) crop(uri);
            });

    private final ActivityResultLauncher<Intent> cropper =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
                String path = result.getData().getStringExtra(AvatarCropActivity.EXTRA_OUTPUT);
                if (path == null) return;
                avatarFile = new File(path);
                Glide.with(this).load(avatarFile)
                        .placeholder(R.drawable.ic_avatar_default)
                        .circleCrop()
                        .into(binding.avatar);
                refreshSaveState();
            });

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityProfileEditBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        store = ProfileStore.get(this);
        api = RetrofitClient.get(this).create(ProfileApi.class);

        initialNickname = store.nickname() == null ? "" : store.nickname().trim();
        initialSignature = store.signature() == null ? "" : store.signature().trim();
        initialBirthday = store.birthday() == null ? "" : store.birthday();
        birthdayValue = initialBirthday;
        binding.nickname.setText(initialNickname);
        binding.signature.setText(initialSignature);
        renderBirthday();
        renderAvatar();
        binding.accountId.setText(String.valueOf(SessionManager.get(this).userId()));

        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { refreshSaveState(); }
        };
        binding.nickname.addTextChangedListener(watcher);
        binding.signature.addTextChangedListener(watcher);

        binding.back.setOnClickListener(v -> attemptBack());
        binding.save.setOnClickListener(v -> save());
        binding.changeAvatar.setOnClickListener(v ->
                picker.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build()));
        binding.birthdayRow.setOnClickListener(v -> pickBirthday());
        binding.idRow.setOnClickListener(v -> copyId());
        refreshSaveState();
        loadProfile();
    }

    private void renderAvatar() {
        long fileId = store.avatarFileId();
        if (avatarFile != null) {
            Glide.with(this).load(avatarFile).circleCrop()
                    .placeholder(R.drawable.ic_avatar_default).into(binding.avatar);
        } else if (fileId > 0) {
            AuthGlideModule.file(this, fileId).circleCrop()
                    .placeholder(R.drawable.ic_avatar_default)
                    .error(R.drawable.ic_avatar_default)
                    .into(binding.avatar);
        } else {
            binding.avatar.setImageResource(R.drawable.ic_avatar_default);
        }
    }

    private void loadProfile() {
        if (request != null) return;
        request = api.profile();
        request.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<ProfileApi.Profile>> call,
                                             Response<ApiResponse<ProfileApi.Profile>> response) {
                request = null;
                ApiResponse<ProfileApi.Profile> reply = response.body();
                if (reply == null || !reply.isSuccess() || reply.data == null || finishing) return;
                store.save(reply.data);
                initialNickname = reply.data.nickname == null ? "" : reply.data.nickname.trim();
                initialSignature = reply.data.signature == null ? "" : reply.data.signature.trim();
                initialBirthday = reply.data.birthday == null ? "" : reply.data.birthday;
                birthdayValue = initialBirthday;
                binding.nickname.setText(initialNickname);
                binding.signature.setText(initialSignature);
                renderBirthday();
                renderAvatar();
                refreshSaveState();
            }

            @Override public void onFailure(Call<ApiResponse<ProfileApi.Profile>> call, Throwable failure) {
                request = null;
                // 离线时沿用本地镜像，仍可编辑，保存时再提示
            }
        });
    }

    private void crop(Uri uri) {
        cropper.launch(new Intent(this, AvatarCropActivity.class)
                .putExtra(AvatarCropActivity.EXTRA_URI, uri));
    }

    private void pickBirthday() {
        CalendarConstraints constraints = new CalendarConstraints.Builder()
                .setValidator(DateValidatorPointBackward.now())
                .build();
        MaterialDatePicker<Long> dialog = MaterialDatePicker.Builder.datePicker()
                .setTitleText("选择生日")
                .setSelection(parseSelection())
                .setCalendarConstraints(constraints)
                .build();
        dialog.addOnPositiveButtonClickListener(selection -> {
            LocalDate date = Instant.ofEpochMilli(selection).atZone(ZoneOffset.UTC).toLocalDate();
            birthdayValue = date.format(SERVER_DAY);
            renderBirthday();
            refreshSaveState();
        });
        dialog.show(getSupportFragmentManager(), "birthday");
    }

    private long parseSelection() {
        try {
            if (birthdayValue.isEmpty()) return MaterialDatePicker.todayInUtcMilliseconds();
            return LocalDate.parse(birthdayValue, SERVER_DAY).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        } catch (RuntimeException ignored) {
            return MaterialDatePicker.todayInUtcMilliseconds();
        }
    }

    private void renderBirthday() {
        if (birthdayValue.isEmpty()) {
            binding.birthday.setText("未设置");
            return;
        }
        try {
            binding.birthday.setText(LocalDate.parse(birthdayValue, SERVER_DAY).format(HUMAN_DAY));
        } catch (RuntimeException ignored) {
            binding.birthday.setText(birthdayValue);
        }
    }

    private void copyId() {
        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        manager.setPrimaryClip(ClipData.newPlainText("账号 ID", binding.accountId.getText()));
        Toast.makeText(this, "账号 ID 已复制", Toast.LENGTH_SHORT).show();
    }

    private String nickname() {
        Editable value = binding.nickname.getText();
        return value == null ? "" : value.toString().trim();
    }

    private String signature() {
        Editable value = binding.signature.getText();
        return value == null ? "" : value.toString().trim();
    }

    private boolean dirty() {
        return avatarFile != null
                || !nickname().equals(initialNickname)
                || !signature().equals(initialSignature)
                || !birthdayValue.equals(initialBirthday);
    }

    private void refreshSaveState() {
        boolean changed = dirty();
        binding.save.setEnabled(changed && !saving);
        binding.save.setAlpha(changed && !saving ? 1f : 0.4f);
    }

    private void attemptBack() {
        if (!dirty()) {
            finish();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("放弃修改？")
                .setMessage("当前修改尚未保存，返回后将丢失。")
                .setNegativeButton("继续编辑", null)
                .setPositiveButton("放弃修改", (dialog, which) -> finish())
                .show();
    }

    private void save() {
        if (saving || !dirty()) return;
        String nick = nickname();
        if (!nick.equals(initialNickname) && (nick.length() < 2 || nick.length() > 16)) {
            binding.nicknameField.setError("昵称需为 2~16 个字符");
            binding.nickname.requestFocus();
            return;
        }
        binding.nicknameField.setError(null);
        if (!signature().equals(initialSignature) && signature().length() > 50) {
            binding.signatureField.setError("签名不超过 50 个字符");
            return;
        }
        binding.signatureField.setError(null);
        setSaving(true);
        if (avatarFile != null) uploadAvatar();
        else patchProfile();
    }

    private void setSaving(boolean value) {
        saving = value;
        binding.save.setText(value ? "保存中…" : "保存");
        binding.nickname.setEnabled(!value);
        binding.signature.setEnabled(!value);
        binding.changeAvatar.setEnabled(!value);
        binding.birthdayRow.setEnabled(!value);
        refreshSaveState();
    }

    private void uploadAvatar() {
        RequestBody body = RequestBody.create(avatarFile, MediaType.parse("image/jpeg"));
        MultipartBody.Part part = MultipartBody.Part.createFormData("file", avatarFile.getName(), body);
        upload = api.avatar(part);
        upload.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<com.google.gson.JsonObject>> call,
                                             Response<ApiResponse<com.google.gson.JsonObject>> response) {
                upload = null;
                ApiResponse<com.google.gson.JsonObject> reply = response.body();
                if (reply != null && reply.isSuccess()) {
                    patchProfile();
                    return;
                }
                fail(reply != null && reply.message != null ? reply.message : "头像上传失败，请重试");
            }

            @Override public void onFailure(Call<ApiResponse<com.google.gson.JsonObject>> call, Throwable failure) {
                upload = null;
                fail(failure instanceof ConnectException || failure instanceof SocketTimeoutException
                        ? "头像上传失败，请检查网络后重试" : "头像上传失败，请稍后重试");
            }
        });
    }

    private void patchProfile() {
        // 只提交真正修改过的字段：未设置昵称的老账号可以只改签名等其他资料。
        ProfileApi.Patch patch = new ProfileApi.Patch();
        if (!nickname().equals(initialNickname)) patch.nickname = nickname();
        if (!signature().equals(initialSignature)) patch.signature = signature();
        if (!birthdayValue.equals(initialBirthday)) patch.birthday = birthdayValue;
        request = api.update(patch);
        request.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<ProfileApi.Profile>> call,
                                             Response<ApiResponse<ProfileApi.Profile>> response) {
                request = null;
                ApiResponse<ProfileApi.Profile> reply = response.body();
                if (reply != null && reply.isSuccess() && reply.data != null) {
                    store.save(reply.data);
                    finishing = true;
                    Toast.makeText(ProfileEditActivity.this, "资料已保存", Toast.LENGTH_SHORT).show();
                    setResult(RESULT_OK);
                    finish();
                    return;
                }
                fail(reply != null && reply.message != null ? reply.message
                        : "保存失败（HTTP " + response.code() + "）");
            }

            @Override public void onFailure(Call<ApiResponse<ProfileApi.Profile>> call, Throwable failure) {
                request = null;
                fail(failure instanceof ConnectException || failure instanceof SocketTimeoutException
                        ? "无法连接服务器，修改内容已保留，请稍后重试" : "保存失败，修改内容已保留");
            }
        });
    }

    private void fail(String message) {
        if (finishing) return;
        setSaving(false);
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override public void onBackPressed() {
        attemptBack();
    }

    @Override protected void onDestroy() {
        if (request != null) request.cancel();
        if (upload != null) upload.cancel();
        request = null;
        upload = null;
        binding = null;
        super.onDestroy();
    }
}
