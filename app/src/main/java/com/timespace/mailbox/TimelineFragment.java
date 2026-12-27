package com.timespace.mailbox;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.timespace.mailbox.databinding.FragmentTimelineBinding;
import com.timespace.mailbox.databinding.ItemTimelineEventBinding;
import com.timespace.mailbox.databinding.ItemTimelineYearBinding;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Member B: PG-09 growth timeline, PRD v2.1.1. Only unlocked capsules are ever returned. */
public final class TimelineFragment extends Fragment {

    private FragmentTimelineBinding binding;
    private DetailApi api;
    private TimelineAdapter adapter;
    private Call<ApiResponse<List<DetailApi.Group>>> call;
    private boolean preview;

    public TimelineFragment() { super(R.layout.fragment_timeline); }

    @Override public void onViewCreated(View view, Bundle state) {
        binding = FragmentTimelineBinding.bind(view);
        api = RetrofitClient.get(requireContext()).create(DetailApi.class);
        adapter = new TimelineAdapter(capsuleId -> {
            Intent intent = new Intent(requireContext(), CapsuleDetailActivity.class)
                    .putExtra(CapsuleDetailActivity.EXTRA_CAPSULE_ID, capsuleId);
            startActivity(intent);
        });
        binding.timeline.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.timeline.setAdapter(adapter);
        binding.refresh.setOnRefreshListener(this::load);
        binding.retry.setOnClickListener(v -> load());
        load();
    }

    private void load() {
        binding.progress.setVisibility(View.VISIBLE);
        binding.empty.setVisibility(View.GONE);
        binding.refresh.setRefreshing(true);
        if (call != null) call.cancel();
        call = api.timeline(1, 100);
        call.enqueue(new Callback<>() {
            @Override public void onResponse(Call<ApiResponse<List<DetailApi.Group>>> request,
                                             Response<ApiResponse<List<DetailApi.Group>>> response) {
                if (request.isCanceled() || binding == null) return;
                ApiResponse<List<DetailApi.Group>> reply = response.body();
                if (reply != null && reply.isSuccess()) {
                    preview = false;
                    render(reply.data == null ? Collections.emptyList() : reply.data);
                    return;
                }
                if (response.code() == 401 || (reply != null && reply.code == 4010)) return;
                showError(reply == null || reply.message == null ? "时光轴读取失败，请重试" : reply.message);
            }

            @Override public void onFailure(Call<ApiResponse<List<DetailApi.Group>>> request, Throwable failure) {
                if (request.isCanceled() || binding == null) return;
                boolean offline = failure instanceof ConnectException || failure instanceof SocketTimeoutException
                        || failure instanceof NoRouteToHostException || failure instanceof UnknownHostException;
                if (BuildConfig.DEBUG && offline
                        && SessionManager.EMULATOR_SERVER.equals(SessionManager.get(requireContext()).serverUrl())) {
                    preview = true;
                    render(previewGroups());
                    toast("本地预览模式 · 仅展示示例事件");
                    return;
                }
                showError(offline ? "无法连接服务，请确认地址与网络后重试" : "时光轴读取失败，请检查服务日志");
            }
        });
    }

    private void render(List<DetailApi.Group> groups) {
        if (binding == null) return;
        binding.progress.setVisibility(View.GONE);
        binding.refresh.setRefreshing(false);
        List<DetailApi.Group> sorted = new ArrayList<>(groups);
        sorted.sort(Comparator.comparingInt((DetailApi.Group g) -> g.year).reversed());
        List<TimelineAdapter.Row> rows = new ArrayList<>();
        for (DetailApi.Group group : sorted) {
            if (group.events == null || group.events.isEmpty()) continue;
            List<DetailApi.Event> events = new ArrayList<>(group.events);
            events.sort(Comparator.comparing((DetailApi.Event e) -> e.eventTime == null ? "" : e.eventTime).reversed());
            rows.add(TimelineAdapter.Row.year(group.year));
            for (DetailApi.Event event : events) rows.add(TimelineAdapter.Row.event(event));
        }
        adapter.submit(rows);
        binding.empty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        if (rows.isEmpty()) {
            binding.emptyMessage.setText(preview
                    ? "示例时光轴暂无事件"
                    : "时光轴还是空的。开启一枚胶囊后，这里会记录你的成长。");
        }
    }

    private void showError(String message) {
        if (binding == null) return;
        binding.progress.setVisibility(View.GONE);
        binding.refresh.setRefreshing(false);
        binding.empty.setVisibility(View.VISIBLE);
        binding.emptyMessage.setText(message);
        binding.retry.setVisibility(View.VISIBLE);
    }

    private static List<DetailApi.Group> previewGroups() {
        DetailApi.Group current = new DetailApi.Group();
        current.year = 2026;
        current.events = new ArrayList<>();
        current.events.add(event(1001, "REPLY", "给 2026 年的自己回信", "今天终于拆开了这封信，所有的坚持都算数。", "2026-12-21 09:30:00"));
        current.events.add(event(1001, "UNLOCK", "开启来信：写给毕业时的自己", null, "2026-12-20 10:00:00"));
        current.events.add(event(1001, "CREATE", "封存记忆：写给毕业时的自己", "希望你看到这封信时，依然记得今天为什么出发。", "2026-06-01 10:00:00"));
        DetailApi.Group previous = new DetailApi.Group();
        previous.year = 2025;
        previous.events = new ArrayList<>();
        previous.events.add(event(1002, "UNLOCK", "开启来信：普通日子的小惊喜", null, "2025-11-11 08:30:00"));
        previous.events.add(event(1002, "CREATE", "封存记忆：普通日子的小惊喜", "留给未来某一天的你。", "2025-01-01 12:00:00"));
        return java.util.Arrays.asList(current, previous);
    }

    private static DetailApi.Event event(long id, String type, String title, String snippet, String time) {
        DetailApi.Event event = new DetailApi.Event();
        event.capsuleId = id;
        event.eventType = type;
        event.title = title;
        event.snippet = snippet;
        event.eventTime = time;
        return event;
    }

    private void toast(String text) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show();
    }

    @Override public void onDestroyView() {
        if (call != null) call.cancel();
        if (binding != null) {
            binding.timeline.setAdapter(null);
            binding = null;
        }
        super.onDestroyView();
    }

    interface Listener { void open(long capsuleId); }

    static final class TimelineAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private static final int YEAR = 0;
        private static final int EVENT = 1;
        private final List<Row> rows = new ArrayList<>();
        private final Listener listener;

        TimelineAdapter(Listener listener) { this.listener = listener; }

        void submit(List<Row> next) {
            rows.clear();
            rows.addAll(next);
            notifyDataSetChanged();
        }

        @Override public int getItemViewType(int position) { return rows.get(position).type; }

        @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            if (viewType == YEAR) {
                return new YearHolder(ItemTimelineYearBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }
            return new EventHolder(ItemTimelineEventBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            Row row = rows.get(position);
            if (row.type == YEAR) {
                ((YearHolder) holder).year.setText(row.year + " 年");
                return;
            }
            EventHolder eventHolder = (EventHolder) holder;
            DetailApi.Event event = row.event;
            eventHolder.type.setText(label(event.eventType));
            eventHolder.title.setText(event.title == null ? "时空胶囊" : event.title);
            eventHolder.time.setText(event.eventTime == null ? "时间待同步" : event.eventTime);
            if (event.snippet == null || event.snippet.trim().isEmpty()) {
                eventHolder.snippet.setVisibility(View.GONE);
            } else {
                eventHolder.snippet.setVisibility(View.VISIBLE);
                eventHolder.snippet.setText(event.snippet);
            }
            eventHolder.card.setOnClickListener(v -> listener.open(event.capsuleId));
        }

        @Override public int getItemCount() { return rows.size(); }

        private static String label(String type) {
            if ("UNLOCK".equals(type) || "开启来信".equals(type)) return "开启来信";
            if ("REPLY".equals(type) || "写下回信".equals(type)) return "写下回信";
            if ("CREATE".equals(type) || "封存记忆".equals(type)) return "封存记忆";
            return type == null ? "时空事件" : type;
        }

        static final class Row {
            final int type;
            final int year;
            final DetailApi.Event event;
            private Row(int type, int year, DetailApi.Event event) {
                this.type = type;
                this.year = year;
                this.event = event;
            }
            static Row year(int year) { return new Row(YEAR, year, null); }
            static Row event(DetailApi.Event event) { return new Row(EVENT, 0, event); }
        }

        static final class YearHolder extends RecyclerView.ViewHolder {
            final android.widget.TextView year;
            YearHolder(ItemTimelineYearBinding view) {
                super(view.getRoot());
                this.year = view.year;
            }
        }

        static final class EventHolder extends RecyclerView.ViewHolder {
            final ItemTimelineEventBinding view;
            final android.widget.TextView type;
            final android.widget.TextView title;
            final android.widget.TextView snippet;
            final android.widget.TextView time;
            final View card;
            EventHolder(ItemTimelineEventBinding view) {
                super(view.getRoot());
                this.view = view;
                this.type = view.type;
                this.title = view.title;
                this.snippet = view.snippet;
                this.time = view.time;
                this.card = view.card;
            }
        }
    }
}
