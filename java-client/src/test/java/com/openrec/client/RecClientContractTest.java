package com.openrec.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.openrec.proto.JsonReq;
import com.openrec.proto.biz.push.EventReq;
import com.openrec.proto.biz.push.ItemReq;
import com.openrec.proto.biz.push.UserReq;
import com.openrec.proto.biz.recommend.RecommendReq;
import com.openrec.proto.model.Event;
import com.openrec.proto.model.Item;
import com.openrec.proto.model.User;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.Test;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class RecClientContractTest {
    private JsonObject sent;

    private static String fixture(String name) throws IOException {
        return Files.readString(Path.of("../testdata", name + ".json"));
    }

    private RecClient responding(String payload) {
        OkHttpClient http = new OkHttpClient.Builder().addInterceptor(chain -> {
            Buffer body = new Buffer();
            chain.request().body().writeTo(body);
            sent = JsonParser.parseString(body.readUtf8()).getAsJsonObject();
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200)
                    .message("OK").body(ResponseBody.create(MediaType.parse("application/json"), payload)).build();
        }).build();
        return new RecClient("http://example.test", http);
    }

    private static void invalid(Runnable call, String payload) {
        try {
            call.run();
            fail("Accepted invalid response: " + payload);
        } catch (com.google.gson.JsonParseException expected) {
            // A protocol failure must never become a successful acknowledgement.
        }
    }

    @Test
    public void rejectsInvalidResponses() throws IOException {
        for (var row : JsonParser.parseString(fixture("invalid-response")).getAsJsonArray()) {
            String raw = row.getAsString();
            RecClient client = responding(raw);
            invalid(() -> client.pushItems(new ItemReq()), raw);
            invalid(() -> client.recommendUsers(new RecommendReq()), raw);
        }
    }

    @Test
    public void successfulRecommendationsRequireResults() {
        for (String data : List.of("null", "{}", "{\"results\":null}", "{\"results\":{}}")) {
            RecClient client = responding("{\"code\":200,\"status\":true,\"data\":" + data + "}");
            invalid(() -> client.recommend(new RecommendReq()), data);
        }
    }

    @Test
    public void preservesBusinessFailures() throws IOException {
        var rejection = responding(fixture("business-error")).recommendItems(new RecommendReq());
        assertEquals(400, rejection.getCode());
        assertFalse(rejection.isStatus());
        assertNull(rejection.getData());
        assertEquals("bad", rejection.getMsg());
        assertFalse(responding("{\"code\":200,\"status\":false}").pushItems(new ItemReq()).isStatus());
    }

    private static <T> JsonReq<T> envelope(String id, T request) {
        JsonReq<T> req = new JsonReq<>(request);
        req.setRequestId(id);
        return req;
    }

    @Test
    public void pushContractsAndNullAcknowledgements() throws IOException {
        RecClient client = responding("{\"code\":200,\"status\":true,\"data\":null}");
        Item item = new Item();
        item.setId("i1");
        item.setSubcategory("science");
        item.setScene("home");
        item.setPubTime("1710000000");
        item.setStatus(1);
        ItemReq items = new ItemReq();
        items.setData(List.of(item));
        var result = client.pushItems(envelope("push-item", items));
        assertTrue(result.isStatus());
        assertNull(result.getData());
        assertEquals(JsonParser.parseString(fixture("push-item")), sent);

        User user = new User();
        user.setId("u1");
        user.setDeviceId("d1");
        user.setTags(List.of("science"));
        user.setAge(23);
        UserReq users = new UserReq();
        users.setData(List.of(user));
        assertTrue(client.pushUsers(envelope("push-user", users)).isStatus());
        assertEquals(JsonParser.parseString(fixture("push-user")), sent);

        Event event = new Event();
        event.setEventId("action-1");
        event.setUserId("u1");
        event.setItemId("i1");
        event.setTraceId("list-42");
        event.setRequestId("request-42");
        event.setPosition(1);
        event.setScene("home");
        event.setType("expose");
        event.setTime("1710000010");
        event.setLogin(true);
        EventReq events = new EventReq();
        events.setData(List.of(event));
        assertTrue(client.pushEvents(envelope("push-event", events)).isStatus());
        assertEquals(JsonParser.parseString(fixture("push-event")), sent);
    }

    private void assertTarget(String expected) {
        assertEquals("stable", sent.get("requestId").getAsString());
        var body = sent.getAsJsonObject("body");
        assertEquals(expected, body.get("targetType").getAsString());
        assertEquals(expected, body.getAsJsonObject("params").get("targetType").getAsString());
        assertEquals("guess", body.getAsJsonObject("params").get("placement").getAsString());
    }

    @Test
    public void typedEndpointsPreserveRequestAndDecodeUserDetails() throws IOException {
        RecClient client = responding(fixture("recommend-user"));
        RecommendReq req = new RecommendReq();
        req.setTargetType("conflict");
        req.setParams(Map.of("targetType", "conflict", "placement", "guess"));
        var request = envelope("stable", req);
        client.recommendUsers(request);
        assertTarget("user");
        RecClient items = responding(fixture("recommend-item"));
        items.recommendItems(request);
        assertTarget("item");
        items.recommend(request);
        assertTarget("item");
        assertEquals("conflict", req.getTargetType());
        assertEquals("conflict", req.getParams().get("targetType"));
        var data = client.recommendUsers(new RecommendReq()).getData();
        assertEquals("user", sent.getAsJsonObject("body").get("targetType").getAsString());
        assertEquals("user", data.getContext().getTargetType());
        assertTrue(data.getContext().isTimedOut());
        assertTrue(data.getContext().isDegraded());
        assertEquals("d2", data.getDetailInfos().get(0).getDeviceId());
        assertEquals(0.0, data.getResults().get(0).getRankScore(), 0);
        assertNull(data.getResults().get(0).getRecallScore());
    }

    @Test
    public void timeoutRetainsCauseWithoutSdkRetry() {
        AtomicInteger calls = new AtomicInteger();
        var http = new OkHttpClient.Builder().addInterceptor(chain -> {
            calls.incrementAndGet();
            throw new SocketTimeoutException("timed out");
        }).build();
        try {
            new RecClient("http://example.test", http).pushEvents(new EventReq());
            fail("Expected timeout");
        } catch (RuntimeException error) {
            assertTrue(error.getCause() instanceof SocketTimeoutException);
        }
        assertEquals(1, calls.get());
    }
}
