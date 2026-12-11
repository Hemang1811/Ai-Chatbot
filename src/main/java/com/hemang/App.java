package com.hemang;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Scanner;

import org.bson.Document;
import com.google.genai.Client;
import com.google.genai.types.Content;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.Part;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Sorts;

public class App 
{
    public static void main( String[] args )
    {
       String apiKey = System.getenv("GEMINI_API_KEY");
       String mongoUri = System.getenv("MONGO_URI");

       if (apiKey == null || apiKey.isBlank() || mongoUri == null || mongoUri.isBlank()) {
            System.err.println("Error: Missing GEMINI_API_KEY or MONGO_URI!");
            return;
       }

       try (Client geminiClient = Client.builder().apiKey(apiKey).build();
             MongoClient mongoClient = MongoClients.create(mongoUri);
             Scanner scanner = new Scanner(System.in)) {

            // Pick a database name and a collection (like a table) inside MongoDB
            MongoDatabase db = mongoClient.getDatabase("chatbot_db");
            MongoCollection<Document> messagesCollection = db.getCollection("messages");

            List<Content> conversationHistory = new ArrayList<>(loadChatHistory(messagesCollection, 20));
            System.out.println("Loaded " + conversationHistory.size() + " previous messages from MongoDB.");

            System.out.println("Chatbot is ready! Type 'exit' to stop.");

            // Step 3 goes right here!
            while (true) {
                System.out.print("\nYou: ");
                String userText = scanner.nextLine().trim();

                // Exit condition
                if (userText.equalsIgnoreCase("exit")) {
                    System.out.println("Chat ended.");
                    break;
                }

                // Skip accidental empty Enter presses
                if (userText.isEmpty()) {
                    continue;
                }

                

                

                // 2. Save both messages to MongoDB (we will write this helper method next)
                conversationHistory.add(
                Content.builder()
                .role("user")
                .parts(List.of(Part.fromText(userText)))
                .build()
                );

                GenerateContentResponse response = geminiClient.models.generateContent(
                        "gemini-3.5-flash-lite",
                        conversationHistory,
                        null
                );
                // 1. Send your message to Gemini and get the response
                String botReply = response.text();
                System.out.println("Bot: " + botReply);
                conversationHistory.add(
                        Content.builder()
                                .role("model")
                                .parts(List.of(Part.fromText(botReply)))
                                .build()
                );
                saveToMongo(messagesCollection, "user", userText);
                saveToMongo(messagesCollection, "assistant", botReply);                
            }

        } catch (Exception e) {
            System.err.println("Something went wrong: " + e.getMessage());
        }
    }
    private static void saveToMongo(MongoCollection<Document> collection, String sender, String text) {
        // MongoDB stores data as JSON-like Documents (Key -> Value pairs)
        Document doc = new Document()
                .append("sender", sender)
                .append("text", text)
                .append("timestamp", Instant.now().toString());

        // Insert the document into the cloud database
        collection.insertOne(doc);
    }

    private static List<Content> loadChatHistory(MongoCollection<Document> collection, int limit) {
        List<Document> recentDocs = new ArrayList<>();

        // Fetch the newest 'limit' messages first, then reverse them into chronological order
        collection.find()
                .sort(Sorts.descending("timestamp"))
                .limit(limit)
                .into(recentDocs);
        Collections.reverse(recentDocs);

        List<Content> history = new ArrayList<>();
        for (Document doc : recentDocs) {
            // Supports either "role"/"content" or "sender"/"text" field names
            String rawRole = doc.containsKey("role") ? doc.getString("role") : doc.getString("sender");
            String text = doc.containsKey("content") ? doc.getString("content") : doc.getString("text");

            if (rawRole == null || text == null || text.isBlank()) {
                continue;
            }

            // Gemini expects "user" or "model" (not "assistant")
            String geminiRole = rawRole.equalsIgnoreCase("user") ? "user" : "model";

            Content content = Content.builder()
                    .role(geminiRole)
                    .parts(List.of(Part.fromText(text)))
                    .build();
            history.add(content);
        }

        return history;
    }
}
