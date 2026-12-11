package com.hemang;

import com.google.genai.Chat;
import com.google.genai.Client;
import com.google.genai.types.GenerateContentResponse;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;

import java.time.Instant;
import java.util.Scanner;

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

            // Start a Gemini chat session (this object remembers past messages!)
            Chat chat = geminiClient.chats.create("gemini-3.5-flash-lite");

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

                // 1. Send your message to Gemini and get the response
                GenerateContentResponse response = chat.sendMessage(userText);
                String botReply = response.text();
                System.out.println("Bot: " + botReply);

                // 2. Save both messages to MongoDB (we will write this helper method next)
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
}
