package androidsamples.java.ManageExpenses.testing;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;

/**
 * Creates the database of an older version from its file in {@code app/schemas}. Does what
 * MigrationTestHelper does on a device; that one finds these files only in an installed test app.
 */
public final class OldDatabase {
    private OldDatabase() {}

    public static SQLiteDatabase create(Context context, String name, int version)
        throws IOException, JSONException {
        File file = new File("schemas/" + ExpenseDatabase.class.getName() + "/" + version + ".json");
        String json = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        JSONObject schema = new JSONObject(json).getJSONObject("database");
        SQLiteDatabase db = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null);
        JSONArray tables = schema.getJSONArray("entities");
        for (int i = 0; i < tables.length(); i++) {
            JSONObject table = tables.getJSONObject(i);
            String tableName = table.getString("tableName");
            db.execSQL(table.getString("createSql").replace("${TABLE_NAME}", tableName));
            JSONArray indices = table.optJSONArray("indices");
            for (int j = 0; indices != null && j < indices.length(); j++) {
                db.execSQL(indices.getJSONObject(j).getString("createSql")
                    .replace("${TABLE_NAME}", tableName));
            }
        }
        JSONArray setup = schema.getJSONArray("setupQueries");
        for (int i = 0; i < setup.length(); i++) db.execSQL(setup.getString(i));
        db.setVersion(version);
        return db;
    }
}
