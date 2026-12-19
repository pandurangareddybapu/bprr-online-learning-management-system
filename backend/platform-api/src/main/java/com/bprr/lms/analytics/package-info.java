/**
 * Read-only reporting. Queries the transactional tables directly through SQL (a reporting read model); it never writes and
 * is never used for access or balance decisions. Replace with ClickHouse fed by CDC when volume justifies it.
 */
package com.bprr.lms.analytics;
