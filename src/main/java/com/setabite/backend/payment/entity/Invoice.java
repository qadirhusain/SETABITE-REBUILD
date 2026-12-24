package com.setabite.backend.payment.entity;

import com.setabite.backend.common.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "invoices")
public class Invoice extends BaseEntity {

    @Column(name = "payment_id", nullable = false, updatable = false)
    private UUID paymentId;

    @Column(name = "invoice_number", nullable = false, updatable = false, length = 16)
    private String invoiceNumber;

    @Column(nullable = false, length = 200)
    private String description;

    @Column(name = "buyer_name", nullable = false, length = 200)
    private String buyerName;

    @Column(name = "buyer_address", length = 500)
    private String buyerAddress;

    @Column(name = "buyer_state", length = 100)
    private String buyerState;

    @Column(name = "buyer_gstin", length = 20)
    private String buyerGstin;

    @Column(name = "base_paise", nullable = false)
    private long basePaise;

    @Column(name = "gst_paise", nullable = false)
    private long gstPaise;

    @Column(name = "total_paise", nullable = false)
    private long totalPaise;
}