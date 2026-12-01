package com.adam.shortener.repo;

import com.amazonaws.services.dynamodbv2.local.embedded.DynamoDBEmbedded;
import com.amazonaws.services.dynamodbv2.local.shared.access.AmazonDynamoDBLocal;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.CreateTableRequest;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;

public final class LocalDynamoDb implements AutoCloseable {

    public static final String TABLE_NAME = "urls";

    private final AmazonDynamoDBLocal server;
    private final DynamoDbClient client;

    private LocalDynamoDb() {
        this.server = DynamoDBEmbedded.create();
        this.client = server.dynamoDbClient();
    }

    public static LocalDynamoDb start() {
        return new LocalDynamoDb();
    }

    public DynamoDbClient client() {
        return client;
    }

    public void recreateTable() {
        if (client.listTables().tableNames().contains(TABLE_NAME)) {
            client.deleteTable(request -> request.tableName(TABLE_NAME));
        }
        client.createTable(CreateTableRequest.builder()
                .tableName(TABLE_NAME)
                .billingMode(BillingMode.PAY_PER_REQUEST)
                .attributeDefinitions(AttributeDefinition.builder()
                        .attributeName("code")
                        .attributeType(ScalarAttributeType.S)
                        .build())
                .keySchema(KeySchemaElement.builder()
                        .attributeName("code")
                        .keyType(KeyType.HASH)
                        .build())
                .build());
    }

    @Override
    public void close() {
        client.close();
        server.shutdown();
    }
}
