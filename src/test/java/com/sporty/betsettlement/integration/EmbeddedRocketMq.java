package com.sporty.betsettlement.integration;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.apache.rocketmq.broker.BrokerController;
import org.apache.rocketmq.common.BrokerConfig;
import org.apache.rocketmq.common.TopicConfig;
import org.apache.rocketmq.common.constant.PermName;
import org.apache.rocketmq.common.namesrv.NamesrvConfig;
import org.apache.rocketmq.namesrv.NamesrvController;
import org.apache.rocketmq.remoting.netty.NettyClientConfig;
import org.apache.rocketmq.remoting.netty.NettyServerConfig;
import org.apache.rocketmq.store.config.MessageStoreConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.util.Assert;
import org.springframework.util.FileSystemUtils;

/**
 * A real RocketMQ name server and broker running inside the test JVM, so the RocketMQ adapters can be
 * tested end to end without Docker. Its data lives in a temporary directory that is deleted on stop, and
 * RocketMQ's logs go to {@code target/logs/rocketmqlogs}: the pom sets the test JVM's {@code user.home}
 * to {@code target}.
 *
 * <p>It runs as a {@link SmartLifecycle} with the lowest phase, so it starts before the application's
 * RocketMQ consumer and stops after it. {@link #start()} returns once the name server routes the topics.
 */
final class EmbeddedRocketMq implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(EmbeddedRocketMq.class);
    private static final String CLUSTER = "DefaultCluster";
    private static final String BROKER_NAME = "embedded-broker";
    private static final int QUEUES_PER_TOPIC = 4;
    private static final Duration REGISTRATION_TIMEOUT = Duration.ofSeconds(30);

    private final int nameServerPort;
    private final List<String> topics;
    private Path dataDir;
    private NamesrvController nameServer;
    private BrokerController broker;
    private volatile boolean running;

    EmbeddedRocketMq(int nameServerPort, String... topics) {
        this.nameServerPort = nameServerPort;
        this.topics = List.of(topics);
    }

    @Override
    public void start() {
        long started = System.nanoTime();
        try {
            dataDir = Files.createTempDirectory("embedded-rocketmq-");
            nameServer = startNameServer();
            broker = startBroker();
            awaitTopicRoutes();
            running = true;
            log.info("Embedded RocketMQ started in {} ms: name server 127.0.0.1:{}, broker {}, topics {}",
                    Duration.ofNanos(System.nanoTime() - started).toMillis(), nameServerPort, broker.getBrokerAddr(),
                    topics);
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            stop();
            throw new IllegalStateException("Could not start the embedded RocketMQ", e);
        }
    }

    private NamesrvController startNameServer() throws Exception {
        NamesrvConfig config = new NamesrvConfig();
        config.setKvConfigPath(dataDir.resolve("namesrv").resolve("kvConfig.json").toString());
        config.setConfigStorePath(dataDir.resolve("namesrv").resolve("namesrv.properties").toString());
        NettyServerConfig serverConfig = new NettyServerConfig();
        serverConfig.setListenPort(nameServerPort);
        NamesrvController controller = new NamesrvController(config, serverConfig);
        Assert.state(controller.initialize(), "The embedded RocketMQ name server did not initialise");
        controller.start();
        return controller;
    }

    private BrokerController startBroker() throws Exception {
        // The broker also listens on (port - 2) for its "fast" channel, so that port must be free too.
        int port = freePortWithFreePortTwoBelow();
        BrokerConfig config = new BrokerConfig();
        config.setBrokerClusterName(CLUSTER);
        config.setBrokerName(BROKER_NAME);
        config.setBrokerIP1("127.0.0.1");
        config.setNamesrvAddr("127.0.0.1:" + nameServerPort);
        config.setListenPort(port);
        NettyServerConfig serverConfig = new NettyServerConfig();
        serverConfig.setListenPort(port);
        MessageStoreConfig storeConfig = new MessageStoreConfig();
        Path store = dataDir.resolve("store");
        storeConfig.setStorePathRootDir(store.toString());
        storeConfig.setStorePathCommitLog(store.resolve("commitlog").toString());
        storeConfig.setMappedFileSizeCommitLog(16 * 1024 * 1024);
        storeConfig.setMaxIndexNum(1_000);
        storeConfig.setMaxHashSlotNum(4_000);
        storeConfig.setHaListenPort(freePort());
        storeConfig.setTimerWheelEnable(false);

        BrokerController controller = new BrokerController(config, serverConfig, new NettyClientConfig(), storeConfig);
        Assert.state(controller.initialize(), "The embedded RocketMQ broker did not initialise");
        // Create the topics before the broker starts, so its first registration already announces them.
        topics.forEach(topic -> controller.getTopicConfigManager().updateTopicConfig(new TopicConfig(topic,
                QUEUES_PER_TOPIC, QUEUES_PER_TOPIC, PermName.PERM_READ | PermName.PERM_WRITE)));
        controller.start();
        return controller;
    }

    /**
     * The broker only registers with name servers its client has already found reachable, which it
     * checks in the background. So the registration inside {@code BrokerController.start()} usually
     * does nothing, and the next one is scheduled 10 seconds later. Register until the name server
     * routes every topic, so the application's producer and consumer find them as soon as they start.
     */
    private void awaitTopicRoutes() throws InterruptedException {
        long deadline = System.nanoTime() + REGISTRATION_TIMEOUT.toNanos();
        while (!topics.stream().allMatch(this::isRouted)) {
            Assert.state(System.nanoTime() < deadline, () -> "The embedded RocketMQ broker did not register topics "
                    + topics + " with its name server within " + REGISTRATION_TIMEOUT);
            broker.registerBrokerAll(true, false, true);
            Thread.sleep(100);
        }
    }

    private boolean isRouted(String topic) {
        return nameServer.getRouteInfoManager().pickupTopicRouteData(topic) != null;
    }

    @Override
    public void stop() {
        running = false;
        if (broker != null) {
            broker.shutdown();
            // Shutting down leaves the commit log and queues memory-mapped, and Windows cannot delete mapped files.
            broker.getMessageStore().destroy();
            broker = null;
        }
        if (nameServer != null) {
            nameServer.shutdown();
            nameServer = null;
        }
        if (dataDir != null) {
            try {
                FileSystemUtils.deleteRecursively(dataDir);
            } catch (IOException e) {
                log.warn("Could not delete the embedded RocketMQ data in {}: {}", dataDir, e.toString());
            }
            dataDir = null;
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return Integer.MIN_VALUE;
    }

    static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("No free port", e);
        }
    }

    private static int freePortWithFreePortTwoBelow() {
        for (int attempt = 0; attempt < 50; attempt++) {
            int port = freePort();
            if (port > 1026 && isFree(port - 2)) {
                return port;
            }
        }
        throw new IllegalStateException("No free port pair for the embedded RocketMQ broker");
    }

    private static boolean isFree(int port) {
        try (ServerSocket ignored = new ServerSocket(port)) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
