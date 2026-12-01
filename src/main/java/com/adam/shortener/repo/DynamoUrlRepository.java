package com.adam.shortener.repo;

import com.adam.shortener.model.UrlMapping;
import java.util.Map;
import java.util.Optional;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.PutItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.ReturnValue;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemResponse;

public class DynamoUrlRepository implements UrlRepository {

    public static final TableSchema<UrlMapping> SCHEMA = TableSchema.fromBean(UrlMapping.class);

    private static final Expression CODE_NOT_TAKEN = Expression.builder()
            .expression("attribute_not_exists(#code)")
            .putExpressionName("#code", "code")
            .build();

    private final DynamoDbClient client;
    private final DynamoDbTable<UrlMapping> table;
    private final String tableName;

    public DynamoUrlRepository(DynamoDbClient client, String tableName) {
        if (client == null) {
            throw new IllegalArgumentException("client must not be null");
        }
        if (tableName == null || tableName.isBlank()) {
            throw new IllegalArgumentException("tableName must not be blank");
        }
        this.client = client;
        this.tableName = tableName;
        this.table = DynamoDbEnhancedClient.builder()
                .dynamoDbClient(client)
                .build()
                .table(tableName, SCHEMA);
    }

    @Override
    public boolean saveIfAbsent(UrlMapping mapping) {
        PutItemEnhancedRequest<UrlMapping> request = PutItemEnhancedRequest.builder(UrlMapping.class)
                .item(mapping)
                .conditionExpression(CODE_NOT_TAKEN)
                .build();
        try {
            table.putItem(request);
            return true;
        } catch (ConditionalCheckFailedException e) {
            return false;
        }
    }

    @Override
    public Optional<UrlMapping> findByCode(String code) {
        return Optional.ofNullable(table.getItem(keyOf(code)));
    }

    @Override
    public Optional<UrlMapping> incrementClicks(String code) {
        UpdateItemRequest request = UpdateItemRequest.builder()
                .tableName(tableName)
                .key(Map.of("code", AttributeValue.fromS(code)))
                .updateExpression("ADD #clicks :one")
                .conditionExpression("attribute_exists(#code)")
                .expressionAttributeNames(Map.of("#clicks", "clicks", "#code", "code"))
                .expressionAttributeValues(Map.of(":one", AttributeValue.fromN("1")))
                .returnValues(ReturnValue.ALL_NEW)
                .build();
        try {
            UpdateItemResponse response = client.updateItem(request);
            return Optional.of(SCHEMA.mapToItem(response.attributes()));
        } catch (ConditionalCheckFailedException e) {
            return Optional.empty();
        }
    }

    private static Key keyOf(String code) {
        return Key.builder().partitionValue(code).build();
    }
}
