package com.salesmanager.core.model.catalog.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** HQ catalogue classifications. Only explicitly approved overrides are persisted here. */
@Entity
@Table(name = "INVOICE_PRODUCT_CODE")
public class InvoiceProductCode {
    @Id
    @Column(name = "MAPPING_ID", length = 160)
    private String id;
    @Column(name = "SKU", nullable = false, length = 128)
    private String sku;
    @Column(name = "PROFILE_CODE", nullable = false, length = 20)
    private String profile;
    @Column(name = "CLASSIFICATION_CODE", nullable = false, length = 40)
    private String code;
    @Column(name = "UNIT_CODE", length = 3)
    private String unit;
    @Version
    private Long revision;

    protected InvoiceProductCode() {}

    public InvoiceProductCode(String sku, String profile, String code, String unit) {
        this.id = profile + ":" + sku;
        this.sku = sku;
        this.profile = profile;
        this.code = code;
        this.unit = unit;
    }

    public String getSku() { return sku; }
    public String getProfile() { return profile; }
    public String getCode() { return code; }
    public String getUnit() { return unit; }
    public Long getRevision() { return revision; }
    public void change(String code, String unit) {
        this.code = code;
        this.unit = unit;
    }
}
