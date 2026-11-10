package com.careLink.backend.dto;

import java.util.List;

/**
 * The result of a batch: how many slots were created, and why the others were skipped,
 * e.g. "Fri 25 Dec: clinic closed (Christmas)" or "Sat 5 Dec 18:30, Dr. Tan: outside opening hours 09:00–18:00".
 */
public record SlotBatchResponse(int created, int skipped, List<String> skippedReasons) {}
