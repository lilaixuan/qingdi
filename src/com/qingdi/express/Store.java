package com.qingdi.express;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 本地订阅存储，不联网、不需要账号。 */
public class Store {

    private static final String TAG = "QingDiStore";
    private static final String PREF = "qingdi_store";
    private static final String KEY = "shipments";
    private static final Object LOCK = new Object();

    private final SharedPreferences prefs;

    public Store(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static String idOf(String carrierCode, String number) {
        return carrierCode + "::" + number;
    }

    public List<Shipment> load() {
        synchronized (LOCK) {
            return readLocked();
        }
    }

    public Shipment find(String id) {
        synchronized (LOCK) {
            for (Shipment s : readLocked()) {
                if (id != null && id.equals(s.id)) return s;
            }
            return null;
        }
    }

    /** 新订阅放最上面；已有订阅原位更新。 */
    public void upsert(Shipment shipment) {
        synchronized (LOCK) {
            List<Shipment> list = readLocked();
            int found = -1;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).id.equals(shipment.id)) {
                    found = i;
                    break;
                }
            }
            if (found >= 0) {
                list.set(found, shipment);
            } else {
                list.add(0, shipment);
            }
            writeLocked(list);
        }
    }

    public void saveAll(List<Shipment> list) {
        synchronized (LOCK) {
            writeLocked(list);
        }
    }

    public void remove(String id) {
        synchronized (LOCK) {
            List<Shipment> list = readLocked();
            for (int i = list.size() - 1; i >= 0; i--) {
                if (list.get(i).id.equals(id)) list.remove(i);
            }
            writeLocked(list);
        }
    }

    public boolean markRead(String id) {
        synchronized (LOCK) {
            List<Shipment> list = readLocked();
            for (Shipment s : list) {
                if (s.id.equals(id)) {
                    if (!s.unread) return false;
                    s.unread = false;
                    writeLocked(list);
                    return true;
                }
            }
            return false;
        }
    }

    public void markAllRead() {
        synchronized (LOCK) {
            List<Shipment> list = readLocked();
            boolean changed = false;
            for (Shipment s : list) {
                if (s.unread) {
                    s.unread = false;
                    changed = true;
                }
            }
            if (changed) writeLocked(list);
        }
    }

    public int unreadCount() {
        synchronized (LOCK) {
            int n = 0;
            for (Shipment s : readLocked()) {
                if (s.unread) n++;
            }
            return n;
        }
    }

    private List<Shipment> readLocked() {
        List<Shipment> list = new ArrayList<>();
        String raw = prefs.getString(KEY, "");
        if (raw == null || raw.length() == 0) return list;
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.optJSONObject(i);
                if (o != null) list.add(Shipment.fromJson(o));
            }
        } catch (Exception e) {
            Log.e(TAG, "读取订阅失败", e);
        }
        return list;
    }

    private void writeLocked(List<Shipment> list) {
        JSONArray array = new JSONArray();
        for (Shipment s : list) {
            try {
                array.put(s.toJson());
            } catch (JSONException e) {
                Log.e(TAG, "保存单条订阅失败", e);
            }
        }
        prefs.edit().putString(KEY, array.toString()).apply();
    }

    public static class Event {
        public String time = "";
        public String context = "";

        public Event() {
        }

        public Event(String time, String context) {
            this.time = time;
            this.context = context;
        }
    }

    public static class Shipment {
        public String id = "";
        public String number = "";
        public String carrierCode = "";
        public String carrierName = "";
        public String statusText = "";
        public String state = "";
        public String latestTime = "";
        public String latestContext = "";
        public String signature = "";
        public String phone = "";
        public long updatedAt = 0L;
        public boolean unread = false;
        public ArrayList<Event> events = new ArrayList<>();

        public boolean isSigned() {
            return "3".equals(state) || statusText.contains("签收");
        }

        public boolean hasProblem() {
            return "2".equals(state) || "4".equals(state) || "6".equals(state)
                    || "7".equals(state) || "14".equals(state)
                    || statusText.contains("疑难") || statusText.contains("拒签")
                    || statusText.contains("退回");
        }

        public static Shipment fromJson(JSONObject o) {
            Shipment s = new Shipment();
            s.number = o.optString("number", "");
            s.carrierCode = o.optString("carrierCode", "");
            s.carrierName = o.optString("carrierName", "快递");
            s.statusText = o.optString("statusText", "");
            s.state = o.optString("state", "");
            s.latestTime = o.optString("latestTime", "");
            s.latestContext = o.optString("latestContext", "");
            s.signature = o.optString("signature", "");
            s.phone = o.optString("phone", "");
            s.updatedAt = o.optLong("updatedAt", 0L);
            s.unread = o.optBoolean("unread", false);
            s.id = o.optString("id", idOf(s.carrierCode, s.number));
            JSONArray events = o.optJSONArray("events");
            if (events != null) {
                for (int i = 0; i < events.length(); i++) {
                    JSONObject e = events.optJSONObject(i);
                    if (e != null) {
                        s.events.add(new Event(e.optString("time", ""), e.optString("context", "")));
                    }
                }
            }
            return s;
        }

        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("number", number);
            o.put("carrierCode", carrierCode);
            o.put("carrierName", carrierName);
            o.put("statusText", statusText);
            o.put("state", state);
            o.put("latestTime", latestTime);
            o.put("latestContext", latestContext);
            o.put("signature", signature);
            o.put("phone", phone);
            o.put("updatedAt", updatedAt);
            o.put("unread", unread);
            JSONArray array = new JSONArray();
            for (Event e : events) {
                JSONObject item = new JSONObject();
                item.put("time", e.time);
                item.put("context", e.context);
                array.put(item);
            }
            o.put("events", array);
            return o;
        }
    }
}
