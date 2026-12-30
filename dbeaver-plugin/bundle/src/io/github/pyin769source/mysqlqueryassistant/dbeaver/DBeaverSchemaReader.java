package io.github.pyin769source.mysqlqueryassistant.dbeaver;

import org.eclipse.core.runtime.Platform;
import org.osgi.framework.Bundle;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public final class DBeaverSchemaReader {
    private static final String MODEL_BUNDLE_ID = "org.jkiss.dbeaver.model";
    private static final String NODE_CLASS =
        "org.jkiss.dbeaver.model.navigator.DBNDatabaseNode";
    private static final String ENTITY_CLASS =
        "org.jkiss.dbeaver.model.struct.DBSEntity";
    private static final String ATTRIBUTE_CLASS =
        "org.jkiss.dbeaver.model.struct.DBSEntityAttribute";
    private static final String ENTITY_TYPE_CLASS =
        "org.jkiss.dbeaver.model.struct.DBSEntityType";
    private static final String OBJECT_CLASS =
        "org.jkiss.dbeaver.model.struct.DBSObject";
    private static final String NAMED_OBJECT_CLASS =
        "org.jkiss.dbeaver.model.DBPNamedObject";
    private static final String PROGRESS_MONITOR_CLASS =
        "org.jkiss.dbeaver.model.runtime.DBRProgressMonitor";
    private static final String VOID_PROGRESS_MONITOR_CLASS =
        "org.jkiss.dbeaver.model.runtime.VoidProgressMonitor";

    private DBeaverSchemaReader() {
    }

    public static List<SelectedTableMetadata> readSelectedTables(
        List<?> selectedNodes
    ) throws Exception {
        validateSelection(selectedNodes);
        ModelApi api = ModelApi.load();
        Object monitor = api.voidProgressMonitorClass.getDeclaredConstructor().newInstance();
        return readSelectedTables(
            selectedNodes,
            node -> readSelectedNode(node, monitor, api)
        );
    }

    static List<SelectedTableMetadata> readSelectedTables(
        List<?> selectedNodes,
        MetadataExtractor extractor
    ) throws Exception {
        validateSelection(selectedNodes);
        List<SelectedTableMetadata> metadata = new ArrayList<>(selectedNodes.size());
        for (Object node : selectedNodes) {
            metadata.add(extractor.extract(node));
        }
        return List.copyOf(metadata);
    }

    private static SelectedTableMetadata readSelectedNode(
        Object node,
        Object monitor,
        ModelApi api
    ) throws Exception {
        if (!api.nodeClass.isInstance(node)) {
            throw new IllegalArgumentException(
                "Import accepts selected table nodes from Database Navigator only."
            );
        }
        Object entity = invoke(api.getObject, node);
        if (!api.entityClass.isInstance(entity)) {
            throw new IllegalArgumentException(
                "Import accepts selected table nodes only. Schema nodes are not "
                    + "expanded; select the specific tables to include."
            );
        }
        Object entityType = invoke(api.getEntityType, entity);
        String typeId = (String) invoke(api.getEntityTypeId, entityType);
        if (!"table".equals(typeId)) {
            throw new IllegalArgumentException(
                "Only physical table metadata is supported; views and other objects "
                    + "are not imported."
            );
        }

        Object parent = invoke(api.getParentObject, entity);
        String tableName = (String) invoke(api.getName, entity);
        Object attributesValue = invoke(api.getAttributes, entity, monitor);
        if (!(attributesValue instanceof Iterable<?> attributes)) {
            throw new IllegalStateException(
                "DBeaver did not return column metadata for " + tableName + "."
            );
        }
        List<String> columnNames = new ArrayList<>();
        for (Object attribute : attributes) {
            if (!api.attributeClass.isInstance(attribute)) {
                throw new IllegalStateException(
                    "DBeaver returned an unsupported table attribute."
                );
            }
            columnNames.add((String) invoke(api.getName, attribute));
        }
        return new SelectedTableMetadata(tableName, parent, columnNames);
    }

    static void validateSelection(List<?> selectedNodes) {
        if (selectedNodes == null || selectedNodes.isEmpty()) {
            throw new IllegalArgumentException("Select at least one table.");
        }
        if (selectedNodes.size() > SchemaJsonSerializer.MAX_SELECTED_TABLES) {
            throw new IllegalArgumentException(
                "Select no more than "
                    + SchemaJsonSerializer.MAX_SELECTED_TABLES
                    + " tables at a time."
            );
        }
    }

    @FunctionalInterface
    interface MetadataExtractor {
        SelectedTableMetadata extract(Object selectedNode) throws Exception;
    }

    private static Object invoke(Method method, Object target, Object... args)
        throws Exception {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof Exception exception) {
                throw exception;
            }
            if (cause instanceof Error exception) {
                throw exception;
            }
            throw new IllegalStateException("DBeaver metadata access failed.", cause);
        }
    }

    private static final class ModelApi {
        private final Class<?> nodeClass;
        private final Class<?> entityClass;
        private final Class<?> attributeClass;
        private final Class<?> voidProgressMonitorClass;
        private final Method getObject;
        private final Method getEntityType;
        private final Method getEntityTypeId;
        private final Method getParentObject;
        private final Method getName;
        private final Method getAttributes;

        private ModelApi(Bundle modelBundle) throws ReflectiveOperationException {
            nodeClass = modelBundle.loadClass(NODE_CLASS);
            entityClass = modelBundle.loadClass(ENTITY_CLASS);
            attributeClass = modelBundle.loadClass(ATTRIBUTE_CLASS);
            Class<?> entityTypeClass = modelBundle.loadClass(ENTITY_TYPE_CLASS);
            Class<?> objectClass = modelBundle.loadClass(OBJECT_CLASS);
            Class<?> namedObjectClass = modelBundle.loadClass(NAMED_OBJECT_CLASS);
            Class<?> progressMonitorClass =
                modelBundle.loadClass(PROGRESS_MONITOR_CLASS);
            voidProgressMonitorClass =
                modelBundle.loadClass(VOID_PROGRESS_MONITOR_CLASS);
            getObject = nodeClass.getMethod("getObject");
            getEntityType = entityClass.getMethod("getEntityType");
            getEntityTypeId = entityTypeClass.getMethod("getId");
            getParentObject = objectClass.getMethod("getParentObject");
            getName = namedObjectClass.getMethod("getName");
            getAttributes = entityClass.getMethod(
                "getAttributes",
                progressMonitorClass
            );
        }

        private static ModelApi load() throws ReflectiveOperationException {
            // The public extension target omits DBeaver's core model bundle; load it from the host.
            Bundle modelBundle = Platform.getBundle(MODEL_BUNDLE_ID);
            if (modelBundle == null) {
                throw new IllegalStateException(
                    "DBeaver's model bundle is unavailable; open this view in DBeaver Community."
                );
            }
            return new ModelApi(modelBundle);
        }
    }
}
