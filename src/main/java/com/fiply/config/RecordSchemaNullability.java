package com.fiply.config;

import com.fasterxml.jackson.databind.JavaType;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Schema;
import org.jspecify.annotations.Nullable;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.stereotype.Component;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
class RecordSchemaNullability implements ModelConverter, OpenApiCustomizer {

    private static final String SCHEMA_REF_PREFIX = "#/components/schemas/";
    private static final String NULL_TYPE = "null";

    private final Map<String, Class<?>> recordsBySchema = new ConcurrentHashMap<>();

    @Override
    public Schema resolve(AnnotatedType type, ModelConverterContext context, Iterator<ModelConverter> chain) {
        if (!chain.hasNext()) {
            return null;
        }
        Schema resolved = chain.next().resolve(type, context, chain);
        Class<?> raw = rawClass(type);
        if (resolved != null && raw != null && raw.isRecord()) {
            String name = resolved.get$ref() != null ? schemaName(resolved.get$ref()) : resolved.getName();
            if (name != null) {
                recordsBySchema.putIfAbsent(name, raw);
            }
        }
        return resolved;
    }

    @Override
    public void customise(OpenAPI openApi) {
        if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
            return;
        }
        Map<String, Schema> schemas = openApi.getComponents().getSchemas();
        Set<String> sentByClients = schemasInRequestBodies(openApi, schemas);
        recordsBySchema.forEach((name, record) -> {
            Schema<?> schema = schemas.get(name);
            if (schema == null || schema.getProperties() == null) {
                return;
            }
            for (RecordComponent component : record.getRecordComponents()) {
                String property = component.getName();
                Schema<?> propertySchema = schema.getProperties().get(property);
                if (propertySchema == null) {
                    continue;
                }
                if (!sentByClients.contains(name)) {
                    require(schema, property);
                }
                if (component.getAnnotatedType().isAnnotationPresent(Nullable.class)) {
                    schema.getProperties().put(property, nullable(propertySchema));
                }
            }
        });
    }

    private static void require(Schema<?> schema, String property) {
        List<String> required = schema.getRequired() == null ? new ArrayList<>() : new ArrayList<>(schema.getRequired());
        if (!required.contains(property)) {
            required.add(property);
            schema.setRequired(required);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Schema<?> nullable(Schema property) {
        if (property.get$ref() != null) {
            Schema wrapper = new Schema<>();
            wrapper.setDescription(property.getDescription());
            wrapper.setAnyOf(List.of(new Schema<>().$ref(property.get$ref()), nullSchema()));
            return wrapper;
        }
        Set<String> types = property.getTypes() == null ? new LinkedHashSet<>() : new LinkedHashSet<>(property.getTypes());
        if (property.getType() != null) {
            types.add(property.getType());
        }
        types.add(NULL_TYPE);
        property.setTypes(types);
        if (property.getEnum() != null && !property.getEnum().contains(null)) {
            List values = new ArrayList<>(property.getEnum());
            values.add(null);
            property.setEnum(values);
        }
        return property;
    }

    private static Schema<?> nullSchema() {
        Schema<?> schema = new Schema<>();
        schema.addType(NULL_TYPE);
        return schema;
    }

    private static Set<String> schemasInRequestBodies(OpenAPI openApi, Map<String, Schema> schemas) {
        Set<String> reached = new HashSet<>();
        if (openApi.getPaths() == null) {
            return reached;
        }
        openApi.getPaths().values().forEach(item -> item.readOperations().stream()
                .map(Operation::getRequestBody)
                .filter(body -> body != null && body.getContent() != null)
                .flatMap(body -> body.getContent().values().stream())
                .forEach(media -> collect(media.getSchema(), schemas, reached)));
        return reached;
    }

    private static void collect(@Nullable Schema<?> schema, Map<String, Schema> schemas, Set<String> reached) {
        if (schema == null) {
            return;
        }
        if (schema.get$ref() != null) {
            String name = schemaName(schema.get$ref());
            if (reached.add(name)) {
                collect(schemas.get(name), schemas, reached);
            }
            return;
        }
        collect(schema.getItems(), schemas, reached);
        if (schema.getAdditionalProperties() instanceof Schema<?> values) {
            collect(values, schemas, reached);
        }
        if (schema.getProperties() != null) {
            schema.getProperties().values().forEach(property -> collect(property, schemas, reached));
        }
        for (Collection<Schema> composed : nonNull(schema.getAllOf(), schema.getAnyOf(), schema.getOneOf())) {
            composed.forEach(part -> collect(part, schemas, reached));
        }
    }

    @SafeVarargs
    private static List<Collection<Schema>> nonNull(@Nullable Collection<Schema>... collections) {
        List<Collection<Schema>> present = new ArrayList<>();
        for (Collection<Schema> collection : collections) {
            if (collection != null) {
                present.add(collection);
            }
        }
        return present;
    }

    private static String schemaName(String ref) {
        return ref.startsWith(SCHEMA_REF_PREFIX) ? ref.substring(SCHEMA_REF_PREFIX.length()) : ref;
    }

    private static @Nullable Class<?> rawClass(AnnotatedType type) {
        if (type.getType() == null) {
            return null;
        }
        if (type.getType() instanceof Class<?> clazz) {
            return clazz;
        }
        JavaType javaType = Json.mapper().constructType(type.getType());
        return javaType.getRawClass();
    }
}
