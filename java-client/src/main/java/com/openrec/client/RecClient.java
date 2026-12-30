package com.openrec.client;

import com.google.gson.reflect.TypeToken;
import com.openrec.client.utils.ToolUtils;
import com.openrec.proto.JsonReq;
import com.openrec.proto.JsonRes;
import com.openrec.proto.biz.push.EventReq;
import com.openrec.proto.biz.push.ItemReq;
import com.openrec.proto.biz.push.UserReq;
import com.openrec.proto.biz.recommend.RecommendReq;
import com.openrec.proto.biz.recommend.RecommendRes;
import com.openrec.proto.model.Item;
import com.openrec.proto.model.User;
import okhttp3.*;

import java.io.IOException;

public class RecClient {

    private static final MediaType PROTOCOL_TYPE = MediaType.parse("application/json; charset=utf-8");
    private static final String API_PATH = "/api";
    private static final String RECOMMEND_PATH = API_PATH + "/recommend";
    private static final String RECOMMEND_ITEM_PATH = RECOMMEND_PATH + "/item";
    private static final String RECOMMEND_USER_PATH = RECOMMEND_PATH + "/user";
    private static final String PUSH_PATH = API_PATH + "/push";
    private static final String PUSH_ITEM_PATH = PUSH_PATH + "/item";
    private static final String PUSH_USER_PATH = PUSH_PATH + "/user";
    private static final String PUSH_EVENT_PATH = PUSH_PATH + "/event";

    private static final TypeToken<JsonRes<String>> PUSH = new TypeToken<>() {
    };
    private static final TypeToken<JsonRes<RecommendRes<Item>>> ITEMS = new TypeToken<>() {
    };
    private static final TypeToken<JsonRes<RecommendRes<User>>> USERS = new TypeToken<>() {
    };

    private final String endpoint;
    private final OkHttpClient client;

    public RecClient(String endpoint) {
        this(endpoint, new OkHttpClient());
    }

    public RecClient(String endpoint, OkHttpClient client) {
        this.endpoint = endpoint.replaceAll("/+$", "");
        this.client = client;
    }

    private <T> JsonRes<T> post(String path, String json, TypeToken<JsonRes<T>> responseType) {
        RequestBody requestBody = RequestBody.create(PROTOCOL_TYPE, json);
        Request request = new Request.Builder()
                .url(endpoint + path)
                .post(requestBody)
                .build();
        try (Response strRes = client.newCall(request).execute()) {
            if (!strRes.isSuccessful()) {
                String detail = strRes.body() == null ? "" : strRes.peekBody(1024).string();
                throw new RecClientHttpException(strRes.code(), detail);
            }
            if (strRes.body() == null) {
                throw new IOException("OpenRec returned an empty response body");
            }
            return ToolUtils.jsonToResponse(strRes.body().string(), responseType.getType());
        } catch (IOException e) {
            throw new RuntimeException("OpenRec request failed: " + path, e);
        }
    }

    public JsonRes<String> pushItems(ItemReq itemReq) {
        return pushItems(new JsonReq<>(itemReq));
    }

    public JsonRes<String> pushUsers(UserReq userReq) {
        return pushUsers(new JsonReq<>(userReq));
    }

    public JsonRes<String> pushEvents(EventReq eventReq) {
        return pushEvents(new JsonReq<>(eventReq));
    }

    public JsonRes<RecommendRes<Item>> recommend(RecommendReq recReq) {
        return recommend(new JsonReq<>(recReq));
    }

    public JsonRes<RecommendRes<Item>> recommendItems(RecommendReq recReq) {
        return recommendItems(new JsonReq<>(recReq));
    }

    public JsonRes<RecommendRes<User>> recommendUsers(RecommendReq recReq) {
        return recommendUsers(new JsonReq<>(recReq));
    }

    public JsonRes<String> pushItems(JsonReq<ItemReq> itemReq) {
        return post(PUSH_ITEM_PATH, ToolUtils.objToJson(itemReq), PUSH);
    }

    public JsonRes<String> pushUsers(JsonReq<UserReq> userReq) {
        return post(PUSH_USER_PATH, ToolUtils.objToJson(userReq), PUSH);
    }

    public JsonRes<String> pushEvents(JsonReq<EventReq> eventReq) {
        return post(PUSH_EVENT_PATH, ToolUtils.objToJson(eventReq), PUSH);
    }

    public JsonRes<RecommendRes<Item>> recommend(JsonReq<RecommendReq> recReq) {
        return post(RECOMMEND_PATH, ToolUtils.recommendationJson(recReq, RecommendReq.TARGET_ITEM), ITEMS);
    }

    public JsonRes<RecommendRes<Item>> recommendItems(JsonReq<RecommendReq> recReq) {
        return post(RECOMMEND_ITEM_PATH, ToolUtils.recommendationJson(recReq, RecommendReq.TARGET_ITEM), ITEMS);
    }

    public JsonRes<RecommendRes<User>> recommendUsers(JsonReq<RecommendReq> recReq) {
        return post(RECOMMEND_USER_PATH, ToolUtils.recommendationJson(recReq, RecommendReq.TARGET_USER), USERS);
    }
}
