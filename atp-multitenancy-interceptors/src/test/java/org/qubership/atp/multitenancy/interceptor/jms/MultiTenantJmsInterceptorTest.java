/*
 * # Copyright 2024-2026 NetCracker Technology Corporation
 * #
 * # Licensed under the Apache License, Version 2.0 (the "License");
 * # you may not use this file except in compliance with the License.
 * # You may obtain a copy of the License at
 * #
 * #      http://www.apache.org/licenses/LICENSE-2.0
 * #
 * # Unless required by applicable law or agreed to in writing, software
 * # distributed under the License is distributed on an "AS IS" BASIS,
 * # WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * # See the License for the specific language governing permissions and
 * # limitations under the License.
 */

package org.qubership.atp.multitenancy.interceptor.jms;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.apache.activemq.junit.EmbeddedActiveMQBroker;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;
import org.qubership.atp.multitenancy.core.header.CustomHeader;
import org.qubership.atp.multitenancy.interceptor.jms.config.QueueMessageListener;
import org.qubership.atp.multitenancy.interceptor.jms.config.TestConfiguration;
import org.qubership.atp.multitenancy.interceptor.jms.config.TopicMessageListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import jakarta.jms.JMSException;
import jakarta.jms.TextMessage;
import lombok.extern.slf4j.Slf4j;

@SpringBootTest
@Slf4j
@ContextConfiguration(classes = {TestConfiguration.class, QueueMessageListener.class, TopicMessageListener.class})
public class MultiTenantJmsInterceptorTest {

    /**
     * Longest wait, in seconds, for a listener method to return.
     */
    private static final long LISTENER_TIMEOUT_SECONDS = 5;

    /**
     * Embedded ActiveMq broker.
     */
    public static EmbeddedActiveMQBroker embeddedBroker = new EmbeddedActiveMQBroker();

    @BeforeAll
    public static void beforeClass() {
        embeddedBroker.start();
    }

    @AfterAll
    public static void afterClass() {
        embeddedBroker.stop();
    }

    @BeforeEach
    public void beforeEachTest() {
        exceptionHolder.clear();
    }

    @AfterEach
    public void afterEachTest() {
        exceptionHolder.clear();
    }

    /**
     * List of exceptions.
     */
    @Autowired
    private List<Exception> exceptionHolder;

    /**
     * queueJmsTemplate bean.
     */
    @Autowired
    private MultiTenantJmsTemplate queueJmsTemplate;

    /**
     * topicJmsTemplate bean.
     */
    @Autowired
    private MultiTenantJmsTemplate topicJmsTemplate;

    /**
     * queueMessageListenerSpy bean.
     */
    @MockitoSpyBean
    private QueueMessageListener queueMessageListenerSpy;

    /**
     * topicMessageListenerSpy bean.
     */
    @MockitoSpyBean
    private TopicMessageListener topicMessageListenerSpy;

    /**
     * Test of setting TenantId from X_PROJECT_ID header received in the message via JMS queue.
     *
     * @throws Exception in case JMS errors occurred.
     */
    @Test
    public void testInitDefaultJmsListenerContainerFactoryShouldReturnEqualTenantIdFromTenantContextAndXProjectIdHeaderWhenJmsMessageReceived() throws Exception {
        Map<String, Object> prop = new HashMap<>();
        prop.put(CustomHeader.X_PROJECT_ID, TestConstant.TEST_TENANT_ID);
        CountDownLatch processed = new CountDownLatch(1);
        Mockito.doAnswer(countDownAfterRealMethod(processed))
                .when(queueMessageListenerSpy).queueJmsListenerMethod(Mockito.any());
        embeddedBroker.pushMessageWithProperties(TestConstant.QUEUE_NAME, TestConstant.MESSAGE_TEXT, prop);
        assertListenerReturned(processed);
        if (!exceptionHolder.isEmpty()) {
            fail();
        }
    }

    /**
     * Test of setting TenantId from X_PROJECT_ID header received in the message via JMS topic.
     *
     * @throws Exception in case JMS errors occurred.
     */
    @Test
    public void testInitDefaultJmsListenerContainerFactoryTopicShouldReturnEqualTenantIdFromTenantContextAndXProjectIdHeaderWhenJmsMessageReceived() throws Exception {
        Map<String, Object> prop = new HashMap<>();
        prop.put(CustomHeader.X_PROJECT_ID, TestConstant.TEST_TENANT_ID);
        CountDownLatch processed = new CountDownLatch(1);
        Mockito.doAnswer(countDownAfterRealMethod(processed))
                .when(topicMessageListenerSpy).topicJmsListenerMethod(Mockito.any());
        embeddedBroker.pushMessageWithProperties(TestConstant.TOPIC_NAME_WITH_DESTINATION_TYPE, TestConstant.MESSAGE_TEXT, prop);
        assertListenerReturned(processed);
        if (!exceptionHolder.isEmpty()) {
            fail();
        }
    }

    /**
     * Test of setting X_PROJECT_ID header to a message sent via JMS queue.
     *
     * @throws JMSException in case JMS errors occurred.
     */
    @Test
    public void testConvertAndSendShouldReturnEqualsXProjectIdInReceivedMessageFromQueueByJmsListenerAfterXProjectIdWasSentByMultiTenantJmsTemplate() throws JMSException {
        Map<String, Object> prop = new HashMap<>();
        prop.put(CustomHeader.X_PROJECT_ID, TestConstant.TEST_TENANT_ID);
        queueJmsTemplate.convertAndSend(TestConstant.QUEUE_NAME, TestConstant.MESSAGE_TEXT, prop);
        ArgumentCaptor<TextMessage> messageCaptor = ArgumentCaptor.forClass(TextMessage.class);
        Mockito.verify(queueMessageListenerSpy, Mockito.timeout(1000))
                .queueJmsListenerMethod(messageCaptor.capture());
        TextMessage receivedMessage = messageCaptor.getValue();
        Assertions.assertEquals(TestConstant.TEST_TENANT_ID, receivedMessage.getStringProperty(CustomHeader.X_PROJECT_ID));
    }

    /**
     * Test of setting X_PROJECT_ID header to a message sent via JMS topic.
     *
     * @throws JMSException in case JMS errors occurred.
     */
    @Test
    public void testConvertAndSendShouldReturnEqualsXProjectIdInReceivedMessageFromTopicByJmsListenerAfterXProjectIdWasSentByMultiTenantJmsTemplate() throws JMSException {
        Map<String, Object> prop = new HashMap<>();
        prop.put(CustomHeader.X_PROJECT_ID, TestConstant.TEST_TENANT_ID);
        topicJmsTemplate.convertAndSend(TestConstant.TOPIC_NAME, TestConstant.MESSAGE_TEXT, prop);
        ArgumentCaptor<TextMessage> messageCaptor = ArgumentCaptor.forClass(TextMessage.class);
        Mockito.verify(topicMessageListenerSpy, Mockito.timeout(100))
                .topicJmsListenerMethod(messageCaptor.capture());
        TextMessage receivedMessage = messageCaptor.getValue();
        Assertions.assertEquals(TestConstant.TEST_TENANT_ID, receivedMessage.getStringProperty(CustomHeader.X_PROJECT_ID));
    }

    /**
     * Test that X_PROJECT_ID header should be set properly for a message sent at default tenant.
     */
    @Test
    public void testReceiveMessageByJmsRequestInterceptorShouldAddExceptionIntoExceptionHolderIfGetTenantInfoIsDefaultAfterXProjectIdWasSentAsNull()
            throws InterruptedException {
        Map<String, Object> prop = new HashMap<>();
        prop.put(CustomHeader.X_PROJECT_ID, null);
        CountDownLatch processed = new CountDownLatch(1);
        Mockito.doAnswer(countDownAfterRealMethod(processed))
                .when(topicMessageListenerSpy).topicJmsListenerMethod(Mockito.any());
        topicJmsTemplate.convertAndSend(TestConstant.TOPIC_NAME, TestConstant.MESSAGE_TEXT, prop);
        assertListenerReturned(processed);

        // Exception is expected in the holder:
        //  java.lang.RuntimeException: TenantContext contains not correct tenantId
        Assertions.assertFalse(exceptionHolder.isEmpty());
    }

    /**
     * Returns an answer that calls the spied method and then counts down {@code latch}.
     *
     * <p>{@code Mockito.verify} is not a substitute: a spy records an invocation before the real method runs,
     * so verification can pass while the listener is still working.</p>
     */
    private static Answer<Object> countDownAfterRealMethod(final CountDownLatch latch) {
        return invocation -> {
            Object result = invocation.callRealMethod();
            latch.countDown();
            return result;
        };
    }

    private static void assertListenerReturned(final CountDownLatch processed) throws InterruptedException {
        Assertions.assertTrue(processed.await(LISTENER_TIMEOUT_SECONDS, TimeUnit.SECONDS),
                "The JMS listener method did not return in time");
    }

    private void fail() {
        if (!exceptionHolder.isEmpty()) {
            Exception exception = exceptionHolder.getFirst();
            if (exception != null) {
                throw new RuntimeException(exception.getMessage());
            }
        }
    }
}
