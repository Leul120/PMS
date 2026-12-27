package com.procurement.procurementservice.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {
    
    @Bean
    public NewTopic poApprovedTopic() {
        return TopicBuilder.name("po.approved")
            .partitions(3)
            .replicas(1)
            .build();
    }

    @Bean
    public NewTopic approvalPendingTopic() {
        return TopicBuilder.name("approval.pending")
            .partitions(3)
            .replicas(1)
            .build();
    }

    @Bean
    public NewTopic approvalReminderTopic() {
        return TopicBuilder.name("approval.reminder")
            .partitions(3)
            .replicas(1)
            .build();
    }

    @Bean
    public NewTopic approvalEscalatedTopic() {
        return TopicBuilder.name("approval.escalated")
            .partitions(3)
            .replicas(1)
            .build();
    }

    @Bean
    public NewTopic spendCommittedTopic() {
        return TopicBuilder.name("spend.committed")
            .partitions(3)
            .replicas(1)
            .build();
    }

    @Bean
    public NewTopic poReceiptUpdatedTopic() {
        return TopicBuilder.name("po.receipt-updated")
            .partitions(3)
            .replicas(1)
            .build();
    }

    @Bean
    public NewTopic erpPoExportTopic() {
        return TopicBuilder.name("erp.po.export")
            .partitions(3)
            .replicas(1)
            .build();
    }
}
