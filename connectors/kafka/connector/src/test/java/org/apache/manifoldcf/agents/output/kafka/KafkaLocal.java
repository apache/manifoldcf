/**
* Licensed to the Apache Software Foundation (ASF) under one or more
* contributor license agreements. See the NOTICE file distributed with
* this work for additional information regarding copyright ownership.
* The ASF licenses this file to You under the Apache License, Version 2.0
* (the "License"); you may not use this file except in compliance with
* the License. You may obtain a copy of the License at
*
* http://www.apache.org/licenses/LICENSE-2.0
*
* Unless required by applicable law or agreed to in writing, software
* distributed under the License is distributed on an "AS IS" BASIS,
* WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
* See the License for the specific language governing permissions and
* limitations under the License.
*/
package org.apache.manifoldcf.agents.output.kafka;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Properties;
import org.apache.kafka.common.utils.Time;
import kafka.server.KafkaConfig;
import kafka.server.KafkaServer;

public class KafkaLocal {

  public KafkaServer kafka;
  public ZooKeeperLocal zookeeper;

  public KafkaLocal(Properties kafkaProperties, Properties zkProperties) throws IOException, InterruptedException {
    KafkaConfig kafkaConfig = new KafkaConfig(kafkaProperties);

    //start local zookeeper
    System.out.println("starting local zookeeper...");
    zookeeper = new ZooKeeperLocal(zkProperties);
    waitForZooKeeper(zkProperties);
    System.out.println("done");

    //start local kafka broker
    kafka = new KafkaServer(kafkaConfig, Time.SYSTEM, scala.Option.empty(), false);
    System.out.println("starting local kafka broker...");

    kafka.startup();
    System.out.println("done");
  }

  private void waitForZooKeeper(Properties zkProperties) throws IOException, InterruptedException {
    String host = zkProperties.getProperty("clientPortAddress", "localhost");
    int port = Integer.parseInt(zkProperties.getProperty("clientPort", "2181"));
    long deadline = System.nanoTime() + 15_000_000_000L;
    IOException lastFailure = null;

    while (System.nanoTime() < deadline) {
      try (Socket socket = new Socket()) {
        socket.connect(new InetSocketAddress(host, port), 200);
        return;
      } catch (IOException e) {
        lastFailure = e;
        Thread.sleep(100);
      }
    }

    throw new IOException("ZooKeeper did not become available at " + host + ":" + port, lastFailure);
  }

  public void stop() {
    //stop kafka broker
    System.out.println("stopping kafka...");
    if (kafka != null) {
      kafka.shutdown();
    }
    System.out.println("done");
  }

}
