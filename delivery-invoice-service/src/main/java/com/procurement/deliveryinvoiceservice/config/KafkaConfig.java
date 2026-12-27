package com.procurement.deliveryinvoiceservice.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {
    
    @Bean
    public NewTopic deliveryCompletedTopic() {
        return TopicBuilder.name("delivery.completed")
            .partitions(3)
            .replicas(1)
            .build();
    }
    
    @Bean
    public NewTopic invoiceDiscrepancyTopic() {
        return TopicBuilder.name("invoice.discrepancy")
            .partitions(3)
            .replicas(1)
            .build();
    }

    @Bean
    public NewTopic disputeRaisedTopic() {
        return TopicBuilder.name("dispute.raised")
            .partitions(3)
            .replicas(1)
            .build();
    }

    @Bean
    public NewTopic disputeResolvedTopic() {
        return TopicBuilder.name("dispute.resolved")
            .partitions(3)
            .replicas(1)
            .build();
    }

    @Bean
    public NewTopic invoicePaidTopic() {
        return TopicBuilder.name("invoice.paid")
            .partitions(3)
            .replicas(1)
            .build();
    }

    @Bean
    public NewTopic invoicePaymentRecordedTopic() {
        return TopicBuilder.name("invoice.payment.recorded")
            .partitions(3)
            .replicas(1)
            .build();
    }

    @Bean
    public NewTopic invoiceApprovalOverdueTopic() {
        return TopicBuilder.name("invoice.approval.overdue")
            .partitions(3)
            .replicas(1)
            .build();
    }

    @Bean
    public NewTopic deliveryReturnRequestedTopic() {
        return TopicBuilder.name("delivery.return.requested").partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic invoiceCorrectionSubmittedTopic() {
        return TopicBuilder.name("invoice.correction.submitted")
            .partitions(3)
            .replicas(1)
            .build();
    }
}
