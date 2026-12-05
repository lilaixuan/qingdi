package com.qingdi.express;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.util.Log;

import java.util.List;

/** 由系统调度的后台检查，约每 30 分钟跑一次，不需要常驻通知。 */
public class CheckJobService extends JobService {

    private static final String TAG = "QingDiJob";
    public static final int JOB_ID = 20261205;
    private static final long PERIOD_MS = 30L * 60L * 1000L;

    private volatile boolean running = false;
    private Thread worker;

    public static void schedule(Context context) {
        try {
            JobScheduler scheduler =
                    (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (scheduler == null) return;

            ComponentName name = new ComponentName(context, CheckJobService.class);
            JobInfo.Builder builder = new JobInfo.Builder(JOB_ID, name)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(PERIOD_MS)
                    .setPersisted(true)
                    .setBackoffCriteria(60L * 1000L, JobInfo.BACKOFF_POLICY_LINEAR);
            int result = scheduler.schedule(builder.build());
            Log.d(TAG, "调度结果=" + result);
        } catch (Exception e) {
            Log.e(TAG, "后台调度失败", e);
        }
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        if (running) return false;
        running = true;
        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    runChecks(getApplicationContext());
                } catch (Throwable t) {
                    Log.e(TAG, "检查快递失败", t);
                } finally {
                    running = false;
                    jobFinished(params, false);
                }
            }
        }, "qingdi-check");
        worker.start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        running = false;
        if (worker != null) worker.interrupt();
        return true;
    }

    private static void runChecks(Context context) {
        Store store = new Store(context);
        List<Store.Shipment> snapshots = store.load();
        if (snapshots.isEmpty()) return;

        for (Store.Shipment snapshot : snapshots) {
            if (Thread.currentThread().isInterrupted()) break;

            // 每查完一个都重新读取，避免覆盖用户在 App 里刚做的增删。
            Store.Shipment s = store.find(snapshot.id);
            if (s == null) continue;

            try {
                TrackApi.Result result = TrackApi.query(
                        s.carrierCode, s.number, s.phone);

                // 接口一时查不到结果时，保留原来的物流信息，不能误清空。
                if ("empty".equals(result.signature)) {
                    if (s.events.isEmpty()) {
                        s.updatedAt = System.currentTimeMillis();
                        store.upsert(s);
                    }
                    continue;
                }

                if (!result.signature.equals(s.signature)) {
                    apply(s, result);
                    s.unread = true;
                    s.updatedAt = System.currentTimeMillis();
                    store.upsert(s);
                    Notify.update(context, s);
                    Log.d(TAG, "有更新: " + s.number);
                } else {
                    s.updatedAt = System.currentTimeMillis();
                    store.upsert(s);
                }
            } catch (Exception e) {
                Log.w(TAG, "检查失败 " + s.number + ": " + e.getMessage());
            }
        }
    }

    static void apply(Store.Shipment s, TrackApi.Result result) {
        s.statusText = result.statusText;
        s.state = result.state;
        s.latestTime = result.latestTime;
        s.latestContext = result.latestContext;
        s.signature = result.signature;
        s.events = result.events;
    }
}
