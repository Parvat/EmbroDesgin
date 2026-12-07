package com.embro.engine.dst;

import java.util.List;

/**
 * A DST file as read: its header, every record up to and including the end record,
 * and any issues found while reading.
 *
 * @param header  the parsed header
 * @param records records in file order; the end record is included when the file has one
 * @param issues  problems found while reading (empty for a clean file)
 */
public record DstFile(DstHeader header, List<DstRecord> records, List<ReadIssue> issues) {

    public DstFile {
        records = List.copyOf(records);
        issues = List.copyOf(issues);
    }

    /** True when the file ends with a proper end record. */
    public boolean hasEnd() {
        return !records.isEmpty() && records.get(records.size() - 1).type() == RecordType.END;
    }
}
