package com.xx.blbl.model.interaction;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One page of comments, or of replies to a comment, as Bilibili sends it. */
public final class CommentPage implements Serializable {
    public Page page;
    public List<Comment> replies;
    public Upper upper;

    /** The pinned comment first, then the page. Empty when nothing is left. */
    public List<Comment> comments() {
        List<Comment> all = new ArrayList<>();
        if (upper != null && upper.top != null && page != null && page.num <= 1) {
            upper.top.pinned = true;
            all.add(upper.top);
        }
        if (replies != null)
            for (Comment comment : replies)
                if (comment != null && (all.isEmpty() || all.get(0).rpid != comment.rpid))
                    all.add(comment);
        return all;
    }

    public static final class Page implements Serializable {
        public int num;
        public int count;
        public int acount;
    }

    public static final class Upper implements Serializable {
        public Comment top;
    }

    public static final class Comment implements Serializable {
        public long rpid;
        public long like;
        /** 1 when this account likes the comment. */
        public int action;
        public int rcount;
        public long ctime;
        public Member member;
        public Content content;
        public transient boolean pinned;

        public String name() {
            return member == null || member.uname == null ? "" : member.uname;
        }

        public String text() {
            return content == null || content.message == null ? "" : content.message.trim();
        }

        /** The pictures of the emotes written in the text, such as "[大哭]". */
        public Map<String, Emote> emotes() {
            Map<String, Emote> usable = new HashMap<>();
            if (content != null && content.emote != null)
                for (Map.Entry<String, Emote> entry : content.emote.entrySet())
                    if (!entry.getKey().isEmpty() && entry.getValue() != null && entry.getValue().url != null)
                        usable.put(entry.getKey(), entry.getValue());
            return usable;
        }

        public List<String> pictures() {
            List<String> urls = new ArrayList<>();
            if (content != null && content.pictures != null)
                for (Picture picture : content.pictures)
                    if (picture != null && picture.img_src != null) urls.add(picture.img_src);
            return urls;
        }
    }

    public static final class Member implements Serializable {
        public String uname;
        public String avatar;
        public Level level_info;
    }

    public static final class Level implements Serializable {
        public int current_level;
    }

    public static final class Content implements Serializable {
        public String message;
        public List<Picture> pictures;
        public Map<String, Emote> emote;
    }

    public static final class Emote implements Serializable {
        public String url;
        public Meta meta;

        public boolean large() {
            return meta != null && meta.size == 2;
        }
    }

    public static final class Meta implements Serializable {
        /** 1 fits a line of text, 2 is a sticker. */
        public int size;
    }

    public static final class Picture implements Serializable {
        public String img_src;
    }
}
