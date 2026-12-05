package com.qingdi.express;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * 使用快递100公开查询页的数据接口，免登录、免密钥。
 * 接口属于对方公开页面，若以后调整，App 会提示查询失败而不会崩溃。
 */
public class TrackApi {

    private static final String UA =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36";
    private static final String REFERER = "https://www.kuaidi100.com/";

    public static class Carrier {
        public final String code;
        public final String name;

        public Carrier(String code, String name) {
            this.code = code;
            this.name = name;
        }
    }

    public static class Result {
        public String statusText = "";
        public String state = "";
        public String latestTime = "";
        public String latestContext = "";
        public String signature = "empty";
        public ArrayList<Store.Event> events = new ArrayList<>();
    }

    public static class ApiException extends Exception {
        public ApiException(String message) {
            super(message);
        }
    }

    /** 输入单号，自动识别快递公司。 */
    public static Carrier detect(String number) throws Exception {
        String url = "https://www.kuaidi100.com/autonumber/autoComNum?resultv2=1&text="
                + encode(number);
        String body = get(url);
        try {
            JSONObject root = new JSONObject(body);
            JSONArray auto = root.optJSONArray("auto");
            if (auto != null) {
                for (int i = 0; i < auto.length(); i++) {
                    JSONObject item = auto.optJSONObject(i);
                    if (item == null) continue;
                    String code = item.optString("comCode", "");
                    if (code.length() > 0) {
                        String name = item.optString("name", "");
                        if (name.length() == 0) name = "快递";
                        return new Carrier(code, name);
                    }
                }
            }
        } catch (Exception e) {
            throw new ApiException("识别快递公司失败，请稍后再试");
        }
        return null;
    }

    /** 查询物流轨迹。phone 可为空，顺丰等部分单号需要手机后四位。 */
    public static Result query(String carrierCode, String number, String phone) throws Exception {
        String temp = String.valueOf(System.currentTimeMillis());
        String url = "https://www.kuaidi100.com/query?type=" + encode(carrierCode)
                + "&postid=" + encode(number)
                + "&phone=" + encode(phone == null ? "" : phone)
                + "&id=1&valicode=&temp=" + temp;
        String body = get(url);

        JSONObject root;
        try {
            root = new JSONObject(body);
        } catch (Exception e) {
            throw new ApiException("物流接口返回异常，请稍后再试");
        }

        String status = root.optString("status", "");
        String message = root.optString("message", "");
        if (!"200".equals(status)) {
            if (message.length() == 0) message = "查询失败，请稍后再试";
            throw new ApiException(message);
        }

        Result result = new Result();
        result.state = root.optString("state", "0");
        boolean ischeck = "1".equals(root.optString("ischeck", "0"));

        JSONArray data = root.optJSONArray("data");
        if (data != null) {
            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.optJSONObject(i);
                if (item == null) continue;
                String context = item.optString("context", "").trim();
                String time = item.optString("time", "").trim();
                if (context.length() == 0) continue;
                if (context.contains("查无结果")) continue;
                result.events.add(new Store.Event(time, context));
            }
        }

        if (result.events.isEmpty()) {
            result.statusText = "暂无物流信息";
            result.signature = "empty";
            return result;
        }

        Store.Event latest = result.events.get(0);
        result.latestTime = latest.time;
        result.latestContext = latest.context;
        boolean noResult = latest.context.contains("查无结果");
        if (noResult) {
            result.statusText = "暂无物流信息";
            result.signature = "empty";
        } else {
            if (ischeck) {
                result.statusText = "已签收";
            } else {
                result.statusText = stateLabel(result.state);
            }
            result.signature = result.events.size() + "@" + latest.time + "@" + latest.context;
        }

        if (result.statusText.length() == 0) result.statusText = "运输中";
        return result;
    }

    public static String stateLabel(String state) {
        if (state == null) return "运输中";
        switch (state) {
            case "0":
                return "运输中";
            case "1":
                return "已揽收";
            case "2":
                return "疑难件";
            case "3":
                return "已签收";
            case "4":
                return "已退签";
            case "5":
                return "派送中";
            case "6":
                return "已退回";
            case "7":
                return "转投中";
            case "8":
                return "清关中";
            case "14":
                return "拒签";
            default:
                return "运输中";
        }
    }

    private static String get(String url) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(9000);
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Referer", REFERER);
            conn.setRequestProperty("Accept", "application/json,text/plain,*/*");
            conn.setRequestProperty("Connection", "close");

            int code = conn.getResponseCode();
            InputStream stream = code >= 200 && code < 400
                    ? conn.getInputStream() : conn.getErrorStream();
            if (stream == null) {
                throw new ApiException("查询失败（" + code + "）");
            }
            String body = readAll(stream);
            if (code < 200 || code >= 400) {
                throw new ApiException("查询失败（" + code + "）");
            }
            if (body == null || body.trim().length() == 0) {
                throw new ApiException("物流接口返回为空");
            }
            return body;
        } catch (ApiException e) {
            throw e;
        } catch (IOException e) {
            throw new ApiException("网络开小差了，请检查网络后再试");
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readAll(InputStream in) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            sb.append(line);
        }
        reader.close();
        return sb.toString();
    }

    private static String encode(String value) throws IOException {
        return URLEncoder.encode(value == null ? "" : value, "UTF-8");
    }

    /** 常用快递公司，用于自动识别失败时手动选择。 */
    public static List<Carrier> commonCarriers() {
        List<Carrier> list = new ArrayList<>();
        list.add(new Carrier("shunfeng", "顺丰速运"));
        list.add(new Carrier("zhongtong", "中通快递"));
        list.add(new Carrier("yuantong", "圆通速递"));
        list.add(new Carrier("yunda", "韵达快递"));
        list.add(new Carrier("shentong", "申通快递"));
        list.add(new Carrier("jd", "京东物流"));
        list.add(new Carrier("jtexpress", "极兔速递"));
        list.add(new Carrier("ems", "EMS"));
        list.add(new Carrier("youzhengguonei", "邮政快递包裹"));
        list.add(new Carrier("debangkuaidi", "德邦快递"));
        list.add(new Carrier("huitongkuaidi", "百世快递"));
        list.add(new Carrier("tiantian", "天天快递"));
        return list;
    }
}
