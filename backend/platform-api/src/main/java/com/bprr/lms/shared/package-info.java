/**
 * Shared kernel: base entity, error model, web infrastructure, security principal and audit events.
 * Open module - every other module may depend on it; it depends on no other module.
 */
@org.springframework.modulith.ApplicationModule(type = org.springframework.modulith.ApplicationModule.Type.OPEN)
package com.bprr.lms.shared;
