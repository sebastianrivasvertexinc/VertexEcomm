package com.salesmanager.core.model.common.audit;

import java.util.Date;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

public class AuditListener {

  @PrePersist
  @PreUpdate
  public void updateAuditSection(Object entity) {
    if (entity instanceof Auditable audit) {
      AuditSection auditSection = audit.getAuditSection();
      if (auditSection == null) {
        auditSection = new AuditSection();
      }

      Date now = new Date();
      auditSection.setDateModified(now);
      if (auditSection.getDateCreated() == null) {
        auditSection.setDateCreated(now);
      }
      audit.setAuditSection(auditSection);
    }
  }
}
