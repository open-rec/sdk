# Java client

[OpenRec SDK](../README.md)

The Java SDK requires JDK 21 for building and Java 21 or newer at runtime. Its `rec-proto`
dependency also targets Java 21. Older Java runtimes are no longer supported.

`java-client` depends on `rec-proto` from the `rec-server` repository. Start in the parent directory of the sibling `rec-server` and `sdk` checkouts. Install the protocol before building the client.

```shell
cd rec-server
mvn clean install -DskipTests
cd ../sdk/java-client
mvn clean install
```

For SDK-only development and CI, `java-client/build-support/rec-proto-pom.xml` builds the
protocol directly without loading the rec-server parent POM. With sibling `sdk/` and
`rec-server/` checkouts, run from the SDK root using JDK 21:

```shell
mvn -f java-client/build-support/rec-proto-pom.xml install -DskipTests
mvn -f java-client/pom.xml test
```

Add the installed client to your Maven project. If the application manages Gson versions,
use the SDK's Gson 2.13.2 or a compatible version with `Strictness.STRICT` support.

```xml
<dependency>
    <groupId>com.openrec</groupId>
    <artifactId>rec-client</artifactId>
    <version>0.2.7</version>
</dependency>
```

## Push and recommend

The demo includes `user_0` and `scene_0`. The push and recommendation calls are independent.
The next list can contain any eligible item in the scene.

```java
RecClient client = new RecClient("http://localhost:13579");

Item item = new Item();
item.setId("item-1");
item.setScene("scene_0");
item.setStatus(1);

ItemReq push = new ItemReq();
push.setCmd(PushCmd.INSERT);
push.setData(Collections.singletonList(item));
JsonRes<String> pushRes = client.pushItems(push);
if (pushRes.getCode() != ProtoCode.SUCCESS || !pushRes.isStatus()) {
    throw new IllegalStateException(pushRes.getMsg());
}

RecommendReq recommend = new RecommendReq();
recommend.setUserId("user_0");
recommend.setScene("scene_0");
recommend.setType("click");
recommend.setSize(10);
JsonRes<RecommendRes<Item>> recRes = client.recommendItems(recommend);

if (recRes.getCode() != ProtoCode.SUCCESS || !recRes.isStatus()) {
    throw new IllegalStateException(recRes.getMsg());
}
List<ScoreResult> results = recRes.getData().getResults();
System.out.println(results.size());
```

Use `pushUsers` and `pushEvents` with `UserReq` and `EventReq`. Use `recommendUsers` when the target
is a user. Setting `debug=true` returns full entities in `detailInfos`, at the cost of additional
serving lookups. With the matching Java 21 `rec-proto`, it also exposes
`getRecallDiagnostics()` on `RecommendRes`: node, channel, status and candidate count before
filtering/ranking/truncation. Final-result `recallScores` describes only the selected items;
it cannot establish whether every recall channel supplied candidates. Go exposes the same
diagnostics as `RecallDiagnostics`; Python exposes them as
`recall_diagnostics`. `itemIds` can provide explicit item triggers.

## Experiment feedback

Render the results of `feed("user_0")`. Call `action` with the original position on visibility
(`"expose"`) or a real click (`"click"`). Pass that event to `send` and keep it for any
[retry](api.md#online-experiments).

```java
import com.openrec.client.RecClient;
import com.openrec.proto.ProtoCode;
import com.openrec.proto.biz.push.EventReq;
import com.openrec.proto.biz.recommend.RecommendReq;
import com.openrec.proto.biz.recommend.RecommendRes;
import com.openrec.proto.model.Event;
import com.openrec.proto.model.Item;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

class FeedbackExample {
    private final RecClient client = new RecClient("http://localhost:13579");

    RecommendRes<Item> feed(String userId) {
        var req = new RecommendReq();
        req.setScene("scene_0");
        req.setUserId(userId);
        req.setSize(10);
        req.setType("click");
        req.setParams(Map.of("placement", "guess"));
        var res = client.recommendItems(req);
        if (res.getCode() != ProtoCode.SUCCESS || !res.isStatus()) {
            throw new IllegalStateException(res.getMsg());
        }
        return res.getData();
    }

    Event action(String userId, RecommendRes<Item> page, int position, String kind) {
        var ctx = page.getContext();
        if (ctx == null || position < 1 || position > page.getResults().size()) {
            throw new IllegalArgumentException("Missing list context or invalid position");
        }
        var event = new Event();
        event.setEventId(UUID.randomUUID().toString());
        event.setUserId(userId);
        event.setLogin(true);
        event.setItemId(page.getResults().get(position - 1).getId());
        event.setPosition(position);
        event.setScene(ctx.getScene());
        event.setTraceId(ctx.getTraceId());
        event.setRequestId(ctx.getRequestId());
        event.setType(kind);
        event.setValue("1");
        event.setTime(Long.toString(Instant.now().getEpochSecond()));
        return event;
    }

    void send(Event event) {
        var req = new EventReq();
        req.setData(List.of(event));
        var ack = client.pushEvents(req);
        if (ack.getCode() != ProtoCode.SUCCESS || !ack.isStatus()) {
            throw new IllegalStateException(ack.getMsg());
        }
    }
}
```
