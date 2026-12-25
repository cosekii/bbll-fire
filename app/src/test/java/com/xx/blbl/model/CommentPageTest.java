package com.xx.blbl.model;

import com.google.gson.Gson;
import com.xx.blbl.model.interaction.CommentPage;

/** The pinned comment shows once, on the first page only. */
public final class CommentPageTest {
    private static CommentPage page(String json) {
        return new Gson().fromJson(json, CommentPage.class);
    }

    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    public static void main(String[] args) {
        String json = "{\"page\":{\"num\":%d},\"upper\":{\"top\":{\"rpid\":7}},"
                + "\"replies\":[{\"rpid\":7},{\"rpid\":8,\"content\":{\"message\":\" x \"}}]}";
        CommentPage first = page(String.format(json, 1));
        check(first.comments().size() == 2 && first.comments().get(0).pinned);
        check(first.comments().get(1).text().equals("x"));
        CommentPage second = page(String.format(json, 2));
        check(second.comments().size() == 2 && !second.comments().get(0).pinned);
        check(page("{\"replies\":null}").comments().isEmpty());
        CommentPage.Comment emotes = page("{\"replies\":[{\"content\":{\"message\":\"[a][b]\",\"emote\":{"
                + "\"[a]\":{\"url\":\"u\",\"meta\":{\"size\":2}},\"[b]\":{}}}}]}").comments().get(0);
        check(emotes.emotes().size() == 1 && emotes.emotes().get("[a]").large());
        check(first.comments().get(1).emotes().isEmpty());
        System.out.println("CommentPageTest ok");
    }
}
