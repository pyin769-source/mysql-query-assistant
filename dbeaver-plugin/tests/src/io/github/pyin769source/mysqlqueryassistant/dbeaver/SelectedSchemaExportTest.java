package io.github.pyin769source.mysqlqueryassistant.dbeaver;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SelectedSchemaExportTest {
    @Test
    void serializesOnlySelectedTableAndColumnNames() {
        Object container = new Object();
        String json = SchemaJsonSerializer.serialize(List.of(
            new SelectedTableMetadata("orders", container, List.of("id", "total"))
        ));

        JsonObject schema = JsonParser.parseString(json).getAsJsonObject();
        assertEquals(Set.of("tables"), schema.keySet());
        JsonObject table = schema.getAsJsonArray("tables").get(0).getAsJsonObject();
        assertEquals(Set.of("name", "columns"), table.keySet());
        assertEquals("orders", table.get("name").getAsString());
        assertEquals(List.of("id", "total"), strings(table.getAsJsonArray("columns")));
        assertFalse(json.contains("containerIdentity"));
        assertFalse(json.contains("data"));
    }

    @Test
    void refusesTablesFromDifferentSchemasOrCatalogs() {
        assertThrows(IllegalArgumentException.class, () ->
            SchemaJsonSerializer.serialize(List.of(
                new SelectedTableMetadata("orders", new Object(), List.of("id")),
                new SelectedTableMetadata("users", new Object(), List.of("id"))
            ))
        );
    }

    @Test
    void readerVisitsOnlyTheExplicitSelection() throws Exception {
        Object ordersNode = new Object();
        Object customersNode = new Object();
        Object container = new Object();
        List<Object> visited = new ArrayList<>();
        List<SelectedTableMetadata> result = DBeaverSchemaReader.readSelectedTables(
            List.of(ordersNode, customersNode),
            selectedNode -> {
                visited.add(selectedNode);
                if (selectedNode == ordersNode) {
                    return new SelectedTableMetadata(
                        "orders",
                        container,
                        List.of("id", "total")
                    );
                }
                return new SelectedTableMetadata(
                    "customers",
                    container,
                    List.of("id", "name")
                );
            }
        );
        String json = SchemaJsonSerializer.serialize(result);

        assertEquals(List.of(ordersNode, customersNode), visited);
        JsonArray columns = JsonParser.parseString(json)
            .getAsJsonObject()
            .getAsJsonArray("tables")
            .get(0)
            .getAsJsonObject()
            .getAsJsonArray("columns");
        assertEquals(List.of("id", "total"), strings(columns));
    }

    @Test
    void refusesEmptyOrOverlargeSelections() {
        assertThrows(IllegalArgumentException.class, () ->
            DBeaverSchemaReader.validateSelection(List.of())
        );
        assertThrows(IllegalArgumentException.class, () ->
            DBeaverSchemaReader.validateSelection(
                new ArrayList<>(java.util.Collections.nCopies(
                    SchemaJsonSerializer.MAX_SELECTED_TABLES + 1,
                    new Object()
                ))
            )
        );
    }

    @Test
    void refusesUnsupportedIdentifierNames() {
        assertThrows(IllegalArgumentException.class, () ->
            SchemaJsonSerializer.serialize(List.of(
                new SelectedTableMetadata("sales orders", new Object(), List.of("id"))
            ))
        );
    }

    private static List<String> strings(JsonArray array) {
        return array.asList().stream().map(value -> value.getAsString()).toList();
    }
}
