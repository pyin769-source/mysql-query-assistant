package io.github.pyin769source.mysqlqueryassistant.dbeaver;

import java.util.List;

public record SelectedTableMetadata(
    String name,
    Object containerIdentity,
    List<String> columnNames
) {
    public SelectedTableMetadata {
        columnNames = List.copyOf(columnNames);
    }
}
