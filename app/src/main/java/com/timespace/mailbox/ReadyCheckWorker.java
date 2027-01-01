package com.timespace.mailbox;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.google.gson.JsonObject;
import java.util.List;
import retrofit2.Call;
import retrofit2.Response;

public class ReadyCheckWorker extends Worker {
    public ReadyCheckWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context ctx = getApplicationContext();
        SessionManager session = SessionManager.get(ctx);
        String server = session.serverUrl();
        long userId = session.userId();
        if (userId == 0 || session.token().isEmpty()) return Result.success();
        // 用户关闭到期提醒：既不推送，也不消耗服务端的待提醒标记，重新开启后仍可收到。
        if (!ProfileStore.get(ctx).remindEnabled()) return Result.success();

        NotificationChannels.ensure(ctx);
        CapsuleApi api = RetrofitClient.get(ctx).create(CapsuleApi.class);
        try {
            Response<ApiResponse<List<JsonObject>>> resp =
                    api.checkReady(null, null, null, null, null).execute();
            ApiResponse<List<JsonObject>> body = resp.body();
            if (body == null || !body.isSuccess() || body.data == null) return Result.success();
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            for (JsonObject item : body.data) {
                long id = item.has("capsuleId") ? item.get("capsuleId").getAsLong() : 0;
                String title = item.has("title") ? item.get("title").getAsString() : "一封来自过去的信";
                int unlockType = item.has("unlockType") ? item.get("unlockType").getAsInt() : 0;
                if (id <= 0) continue;
                NotificationCompat.Builder builder = new NotificationCompat.Builder(ctx, NotificationChannels.CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.ic_dialog_email)
                        .setContentTitle(unlockType == 4 ? "时光盲盒已到开启日" : "一封未来信件可开启")
                        .setContentText(title)
                        .setAutoCancel(true)
                        .setContentIntent(detailIntent(ctx, id));
                if (nm != null) nm.notify((int) (id % Integer.MAX_VALUE), builder.build());
                // 两阶段 ACK：通知成功发出后通知服务端置 notified_ready=1
                try {
                    Response<ApiResponse<JsonObject>> ack = api.notificationAck(id).execute();
                    if (ack.isSuccessful() && ack.body() != null && ack.body().isSuccess()) {
                        // ACK 成功，下次巡检不会再返回
                    }
                } catch (Exception ignored) {
                    // ACK 失败则下次巡检会再提醒，符合 AC-019
                }
            }
            return Result.success();
        } catch (Exception e) {
            return Result.retry();
        }
    }

    /** 点击通知进入对应胶囊详情；详情页仍按原开启条件校验，不做额外放行。 */
    private static PendingIntent detailIntent(Context ctx, long capsuleId) {
        Intent intent = new Intent(ctx, CapsuleDetailActivity.class)
                .putExtra(CapsuleDetailActivity.EXTRA_CAPSULE_ID, capsuleId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, (int) (capsuleId % Integer.MAX_VALUE), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
