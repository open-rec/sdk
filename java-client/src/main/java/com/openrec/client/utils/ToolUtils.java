package com.openrec.client.utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.google.gson.Strictness;
import com.google.gson.reflect.TypeToken;
import com.openrec.proto.JsonReq;
import com.openrec.proto.JsonRes;
import com.openrec.proto.JsonResType;
import com.openrec.proto.ProtoCode;
import com.openrec.proto.biz.recommend.RecommendReq;
import com.openrec.proto.biz.recommend.RecommendRes;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Objects;

public class ToolUtils {

    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();

    public static String objToJson(Object obj) {
        return GSON.toJson(obj);
    }

    public static String recommendationJson(JsonReq<RecommendReq> request, String target) {
        RecommendReq original = request.getBody();
        if (target.equals(original.getTargetType())
                && (original.getParams() == null || !original.getParams().containsKey("targetType"))) {
            return GSON.toJson(request);
        }
        // Only change the wire copy. The caller can reuse the envelope and even immutable params.
        JsonObject envelope = GSON.toJsonTree(request).getAsJsonObject();
        JsonObject body = envelope.getAsJsonObject("body");
        body.addProperty("targetType", target);
        JsonObject params = body.getAsJsonObject("params");
        if (params != null && params.has("targetType")) {
            params.addProperty("targetType", target);
        }
        return GSON.toJson(envelope);
    }

    public static <T> T jsonToObj(String json, Class<T> clazz) {
        return GSON.fromJson(json, clazz);
    }

    public static <T> T jsonToObj(String json, Type type) {
        return GSON.fromJson(json, type);
    }

    public static <T> T jsonToResponse(String json, Class<?> clazz) {
        return jsonToResponse(json, new JsonResType(Objects.requireNonNull(clazz)));
    }

    public static <T> T jsonToResponse(String json, Type type) {
        // JsonRes's no-arg constructor defaults to a successful push. Validate before binding.
        JsonObject envelope = GSON.fromJson(json, JsonObject.class);
        if (validateEnvelope(envelope) && isRecommendation(type)) {
            JsonElement data = envelope.get("data");
            if (!(data instanceof JsonObject object) || !object.has("results")
                    || !object.get("results").isJsonArray()) {
                throw new JsonSyntaxException("OpenRec recommendation requires a results array");
            }
        }
        return GSON.fromJson(envelope, type);
    }

    private static boolean isRecommendation(Type type) {
        return type instanceof ParameterizedType response && response.getRawType() == JsonRes.class
                && TypeToken.get(response.getActualTypeArguments()[0]).getRawType() == RecommendRes.class;
    }

    /** Reject invalid envelopes and return the business outcome of a valid response. */
    private static boolean validateEnvelope(JsonObject envelope) {
        if (envelope == null) {
            throw new JsonSyntaxException("OpenRec requires a response object");
        }
        JsonElement code = envelope.get("code");
        JsonElement status = envelope.get("status");
        if (code == null || !code.isJsonPrimitive() || !code.getAsJsonPrimitive().isNumber()
                || status == null || !status.isJsonPrimitive() || !status.getAsJsonPrimitive().isBoolean()) {
            throw new JsonSyntaxException("OpenRec response requires an integer code and boolean status");
        }
        int value;
        try {
            value = Integer.parseInt(code.getAsString());
        } catch (NumberFormatException e) {
            throw new JsonSyntaxException("OpenRec requires a 32-bit integer code", e);
        }
        return value == ProtoCode.SUCCESS && status.getAsBoolean();
    }
}
