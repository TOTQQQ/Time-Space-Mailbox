package com.timespace.mailbox;

import android.app.Application;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public final class HomeViewModel extends AndroidViewModel {
    static final class HomeData {
        final List<CapsuleApi.Summary> records;
        final long sealed, unlocked, ready;
        final boolean hasLocation;
        HomeData(List<CapsuleApi.Summary> records, long sealed, long unlocked, long ready, boolean hasLocation) {
            this.records = records;
            this.sealed = sealed;
            this.unlocked = unlocked;
            this.ready = ready;
            this.hasLocation = hasLocation;
        }
    }

    public static final class Fix {
        final double lat, lng, accuracy;
        final long time;
        public Fix(double lat, double lng, double accuracy, long time) {
            this.lat = lat;
            this.lng = lng;
            this.accuracy = accuracy;
            this.time = time;
        }
        boolean valid() {
            long age = System.currentTimeMillis() - time;
            return Math.abs(lat) <= 90 && Math.abs(lng) <= 180 && accuracy >= 0
                    && accuracy <= 50 && age >= -60000 && age <= 60000;
        }
    }

    final MutableLiveData<UiState<HomeData>> state = new MutableLiveData<>();
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    final MutableLiveData<Action> action = new MutableLiveData<>();
    private final CapsuleApi api;
    private final SessionManager session;
    private Call<ApiResponse<CapsuleApi.Page>> listing;
    private Call<ApiResponse<CapsuleApi.Page>> statistics;
    private Call<ApiResponse<JsonObject>> mutation;
    CapsuleApi.Filter filter = CapsuleApi.Filter.ALL;
    private Fix fix;
    Fix latestFix() { return fix != null && fix.valid() ? fix : null; }
    private List<CapsuleApi.Summary> preview;
    private boolean automaticPreview;

    boolean isPreview() { return preview != null; }
    boolean isAutomaticPreview() { return automaticPreview; }

    void startPreview() {
        startPreview(false);
    }

    private void startPreview(boolean automatic) {
        if (!BuildConfig.DEBUG) return;
        automaticPreview = automatic;
        preview = java.util.Arrays.asList(
                sample("写给毕业时的自己", 0, false, 1),
                sample("普通日子的小惊喜", 0, false, 4),
                sample("留给下一次回到校园", 0, true, 2),
                sample("入学第一天", 1, false, 1));
        refresh(automatic ? filter : CapsuleApi.Filter.ALL);
    }

    void exitPreview() {
        preview = null;
        automaticPreview = false;
        refresh(filter);
    }

    private static CapsuleApi.Summary sample(String title, int status, boolean ready, int type) {
        CapsuleApi.Summary capsule = new CapsuleApi.Summary();
        capsule.title = title;
        capsule.themeStyle = status == 1 ? 8 : type == 4 ? 4 : type == 2 ? 7 : 6;
        capsule.status = status;
        capsule.canOpen = ready;
        capsule.unlockType = type;
        if (status == 0 && type == 1) {
            capsule.unlockTime = java.time.ZonedDateTime.now(java.time.ZoneId.of("Asia/Shanghai"))
                    .plusDays(3).format(java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss"));
        }
        if (type == 2) capsule.currentDistance = 82.0;
        return capsule;
    }

    static final class Action {
        final long id;
        final boolean unlock;
        final ApiResponse<JsonObject> reply;
        Action(long id, boolean unlock, ApiResponse<JsonObject> reply) {
            this.id = id;
            this.unlock = unlock;
            this.reply = reply;
        }
    }

    public HomeViewModel(Application application) {
        super(application);
        session = SessionManager.get(application);
        api = RetrofitClient.get(application).create(CapsuleApi.class);
    }

    void setFix(Fix fix) {
        this.fix = fix;
        refresh(filter);
    }

    void refresh(CapsuleApi.Filter next) {
        filter = next;
        cancelReadRequests();
        if (isPreview()) {
            List<CapsuleApi.Summary> visible = new ArrayList<>();
            for (CapsuleApi.Summary capsule : preview) {
                if (next == CapsuleApi.Filter.ALL
                        || (next == CapsuleApi.Filter.SEALED && capsule.status == 0 && !capsule.ready())
                        || (next == CapsuleApi.Filter.READY && capsule.ready())
                        || (next == CapsuleApi.Filter.UNLOCKED && capsule.status == 1)) {
                    visible.add(capsule);
                }
            }
            state.setValue(UiState.success(new HomeData(visible, 3, 1, 1, true)));
            return;
        }
        state.setValue(UiState.loading());
        Fix location = fix != null && fix.valid() ? fix : null;
        loadPage(next, location, 1, new ArrayList<>());
    }

    private void loadPage(CapsuleApi.Filter selected, Fix location, int number, List<CapsuleApi.Summary> records) {
        requestPage(selected, location, number, 20, false, page -> {
            if (page.records != null) records.addAll(page.records);
            if (page.records != null && !page.records.isEmpty() && records.size() < page.total) {
                loadPage(selected, location, number + 1, records);
                return;
            }
            if (page.sealedCount != null && page.unlockedCount != null && page.readyCount != null) {
                state.setValue(UiState.success(new HomeData(records, page.sealedCount,
                        page.unlockedCount, page.readyCount, location != null)));
                cacheToRoom(records);
                return;
            }
            requestPage(CapsuleApi.Filter.ALL, location, 1, 1, true, all ->
                    requestPage(CapsuleApi.Filter.UNLOCKED, location, 1, 1, true, unlocked ->
                            requestPage(CapsuleApi.Filter.READY, location, 1, 1, true, ready -> {
                                state.setValue(UiState.success(new HomeData(records,
                                        Math.max(0, all.total - unlocked.total), unlocked.total,
                                        ready.total, location != null)));
                                cacheToRoom(records);
                            })));
        });
    }

    /** 成员 C：列表写入 Room（serverUrl + userId + id 隔离，防剧透清洗在 Writer 内） */
    private void cacheToRoom(List<CapsuleApi.Summary> records) {
        if (records == null || records.isEmpty()) return;
        String server = session.serverUrl();
        long userId = session.userId();
        if (userId == 0) return;
        List<CapsuleEntity> entities = CapsuleCacheWriter.fromSummaries(server, userId, records);
        new Thread(() -> {
            try {
                AppDatabase.get(getApplication()).capsuleDao().upsertCapsules(entities);
            } catch (Exception ignored) {
            }
        }).start();
    }

    private interface PageResult { void accept(CapsuleApi.Page page); }

    private void requestPage(CapsuleApi.Filter selected, Fix fix, int page, int size,
                             boolean forStatistics, PageResult result) {
        Call<ApiResponse<CapsuleApi.Page>> request = api.list(
                selected, fix == null ? null : fix.lat, fix == null ? null : fix.lng,
                fix == null ? null : fix.accuracy, fix == null ? null : fix.time,
                fix == null ? null : "GCJ02", page, size);
        String server = session.serverUrl();
        if (forStatistics) statistics = request;
        else listing = request;
        request.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<CapsuleApi.Page>> call,
                                             Response<ApiResponse<CapsuleApi.Page>> response) {
                if (!takeCurrentRequest(call, forStatistics)) return;
                ApiResponse<CapsuleApi.Page> value = response.body();
                if (value != null && value.isSuccess() && value.data != null) result.accept(value.data);
                else if (response.code() == 401 || (value != null && value.code == 4010)) {
                    state.setValue(UiState.error("登录会话无效，请重新登录后重试"));
                } else {
                    state.setValue(UiState.error(value == null
                            ? "胶囊接口返回异常（HTTP " + response.code() + "）" : value.message));
                }
            }

            @Override public void onFailure(Call<ApiResponse<CapsuleApi.Page>> call, Throwable failure) {
                if (!takeCurrentRequest(call, forStatistics)) return;
                boolean unreachable = failure instanceof java.net.ConnectException
                        || failure instanceof java.net.SocketTimeoutException
                        || failure instanceof java.net.NoRouteToHostException;
                if (BuildConfig.DEBUG && unreachable && SessionManager.EMULATOR_SERVER.equals(server)
                        && server.equals(session.serverUrl())) {
                    startPreview(true);
                } else if (unreachable || failure instanceof java.net.UnknownHostException) {
                    state.setValue(UiState.error("无法连接 " + server + "，请确认服务已启动且地址正确"));
                } else {
                    state.setValue(UiState.error("胶囊请求失败，请检查服务日志或响应格式"));
                }
            }
        });
    }

    private boolean takeCurrentRequest(Call<ApiResponse<CapsuleApi.Page>> call, boolean forStatistics) {
        if (call.isCanceled() || call != (forStatistics ? statistics : listing)) return false;
        if (forStatistics) statistics = null;
        else listing = null;
        return true;
    }

    private void cancelReadRequests() {
        if (listing != null) listing.cancel();
        if (statistics != null) statistics.cancel();
        listing = null;
        statistics = null;
    }

    void mutate(long id, boolean unlock) {
        if (isPreview() || mutation != null) return;
        JsonObject location = new JsonObject();
        if (fix != null && fix.valid()) {
            location.addProperty("currentLat", fix.lat);
            location.addProperty("currentLng", fix.lng);
            location.addProperty("accuracy", fix.accuracy);
            location.addProperty("locationTime", fix.time);
            location.addProperty("coordinateType", "GCJ02");
        }
        mutation = unlock ? api.unlock(id, location) : api.destroy(id);
        busy.setValue(true);
        mutation.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<JsonObject>> call, Response<ApiResponse<JsonObject>> response) {
                if (call.isCanceled()) return;
                ApiResponse<JsonObject> reply = response.body();
                if (reply == null && response.errorBody() != null) {
                    try (var body = response.errorBody()) {
                        reply = new Gson().fromJson(body.string(), new TypeToken<ApiResponse<JsonObject>>() {}.getType());
                    } catch (IOException | RuntimeException ignored) {
                        // Fall back to the generic action error.
                    }
                }
                finish(reply);
            }
            @Override public void onFailure(Call<ApiResponse<JsonObject>> call, Throwable failure) {
                if (!call.isCanceled()) finish(null);
            }
            private void finish(ApiResponse<JsonObject> reply) {
                mutation = null;
                busy.setValue(false);
                if (reply != null && (reply.isSuccess() || (!unlock && reply.code == 4040))) refresh(filter);
                action.setValue(new Action(id, unlock, reply));
            }
        });
    }

    @Override protected void onCleared() {
        cancelReadRequests();
        if (mutation != null) mutation.cancel();
    }
}