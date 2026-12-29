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

Add the installed client to a Maven project:

```xml
<dependency>
    <groupId>com.openrec</groupId>
    <artifactId>rec-client</artifactId>
    <version>0.2.6</version>
</dependency>
```

## Push and recommend

```java
RecClient client = new RecClient("http://localhost:13579");

Item item = new Item();
item.setId("item-1");
item.setScene("home");
item.setStatus(1);

ItemReq push = new ItemReq();
push.setCmd(PushCmd.INSERT);
push.setData(Collections.singletonList(item));
JsonRes<String> pushRes = client.pushItems(push);

RecommendReq recommend = new RecommendReq();
recommend.setUserId("user-1");
recommend.setScene("home");
recommend.setSize(10);
JsonRes<RecommendRes<Item>> recRes = client.recommendItems(recommend);

if (recRes != null && recRes.getCode() == ProtoCode.SUCCESS) {
    List<ScoreResult> results = recRes.getData().getResults();
}
```

Use `pushUsers` and `pushEvents` with `UserReq` and `EventReq`. Use `recommendUsers` when the target
is a user. Setting `debug=true` returns full entities in `detailInfos`, at the cost of additional
serving lookups. With the matching Java 21 `rec-proto`, it also exposes
`getRecallDiagnostics()` on `RecommendRes`: node, channel, status and candidate count before
filtering/ranking/truncation. Final-result `recallScores` describes only the selected items;
it cannot establish whether every recall channel supplied candidates. Go exposes the same
diagnostics as `RecallDiagnostics`; Python exposes them as
`recall_diagnostics`. `itemIds` can provide explicit item triggers.
