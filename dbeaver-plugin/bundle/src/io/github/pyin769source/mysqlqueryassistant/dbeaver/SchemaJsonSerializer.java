package io.github.pyin769source.mysqlqueryassistant.dbeaver;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class SchemaJsonSerializer {
    public static final int MAX_SELECTED_TABLES = 25;
    private static final Gson GSON = new Gson();
    private static final String IDENTIFIER_PATTERN = "[A-Za-z_][A-Za-z0-9_]*";

    private SchemaJsonSerializer() {
    }

    public static String serialize(List<SelectedTableMetadata> tables) {
        if (tables == null || tables.isEmpty()) {
            throw new IllegalArgumentException("Select at least one table.");
        }
        if (tables.size() > MAX_SELECTED_TABLES) {
            throw new IllegalArgumentException(
                "Select no more than " + MAX_SELECTED_TABLES + " tables at a time."
            );
        }

        Object sourceContainer = tables.get(0).containerIdentity();
        if (sourceContainer == null) {
            throw new IllegalArgumentException(
                "Selected tables must belong to a schema or catalog."
            );
        }

        Set<String> tableNames = new HashSet<>();
        JsonArray tableArray = new JsonArray();
        for (SelectedTableMetadata table : tables) {
            if (table.containerIdentity() != sourceContainer) {
                throw new IllegalArgumentException(
                    "Select tables from one schema or catalog at a time."
                );
            }
            validateIdentifier(table.name(), "table");
            if (!tableNames.add(table.name().toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException(
                    "Selected table names must be unique within one schema or catalog."
                );
            }

            JsonArray columns = new JsonArray();
            Set<String> columnNames = new HashSet<>();
            for (String column : table.columnNames()) {
                validateIdentifier(column, "column");
                if (!columnNames.add(column.toLowerCase(Locale.ROOT))) {
                    throw new IllegalArgumentException(
                        "Column names must be unique within each table."
                    );
                }
                columns.add(column);
            }
            JsonObject tableObject = new JsonObject();
            tableObject.addProperty("name", table.name());
            tableObject.add("columns", columns);
            tableArray.add(tableObject);
        }

        JsonObject schema = new JsonObject();
        schema.add("tables", tableArray);
        return GSON.toJson(schema);
    }

    private static void validateIdentifier(String identifier, String kind) {
        if (identifier == null || !identifier.matches(IDENTIFIER_PATTERN)) {
            throw new IllegalArgumentException(
                "The selected " + kind
                    + " name is not supported by the API's simple-identifier schema format."
            );
        }
    }
}
