package com.drivebridge.launcher.core;

import java.util.Locale;
import java.util.List;
import java.util.ArrayList;

/** Explicit commands run locally. Model answers can only nominate a visible action for review. */
public record VoiceCommand(Action action, String query) {
    public enum Action { HOME, APPS, FAVORITES, OPTIONS, SETTINGS, MAP, PHONE, MUSIC,
        NEXT, PLAY, PAUSE, TOGGLE_PLAYBACK, SPLIT, NOTIFICATIONS, OPEN, SEARCH, UNKNOWN }

    public static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[\\u064B-\\u065F\\u0640]", "")
            .replaceAll("[أإآ]", "ا").replace('ى','ي')
            .replaceAll("[\\p{Punct}،؟؛]+", " ").trim().replaceAll("\\s+", " ");
    }

    public static VoiceCommand parse(String raw) {
        String s=normalize(raw).replaceFirst("^(please |لو سمحت )","")
                .replaceFirst("( please| من فضلك)$","");
        if(s.isEmpty() || s.length()>160) return unknown();
        String q=s.replaceFirst("^(open |launch |افتح |شغل تطبيق )(تطبيق )?","");
        Action a=switch(q) {
            case "go home","home","الرئيسية","الشاشة الرئيسية","ارجع للرئيسية" -> Action.HOME;
            case "apps","all apps","show apps","التطبيقات","قائمة التطبيقات","اعرض التطبيقات" -> Action.APPS;
            case "favorites","favourites","المفضلة" -> Action.FAVORITES;
            case "options","الخيارات" -> Action.OPTIONS;
            case "settings","الاعدادات" -> Action.SETTINGS;
            case "map","maps","navigation","الخرائط","الملاحة" -> Action.MAP;
            case "phone","dialer","الهاتف","الاتصال" -> Action.PHONE;
            case "music","music player","الموسيقي","مشغل الموسيقي" -> Action.MUSIC;
            case "next","next song","next track","الاغنية التالية","التالي","المقطع التالي" -> Action.NEXT;
            case "play","resume music","شغل الموسيقي","استئناف" -> Action.PLAY;
            case "pause","pause music","اوقف الموسيقي","ايقاف مؤقت" -> Action.PAUSE;
            case "toggle playback","تشغيل او ايقاف" -> Action.TOGGLE_PLAYBACK;
            case "split screen","configure split","تقسيم الشاشة","قسم الشاشة" -> Action.SPLIT;
            case "notifications","الاشعارات" -> Action.NOTIFICATIONS;
            default -> Action.UNKNOWN;
        };
        if(a!=Action.UNKNOWN)return new VoiceCommand(a,"");
        if(!s.equals(q) && !q.isBlank())return new VoiceCommand(Action.OPEN,q);
        q=s.replaceFirst("^(search for |search |find |ابحث عن |ابحث )","");
        return !s.equals(q) && !q.isBlank()?new VoiceCommand(Action.SEARCH,q):unknown();
    }

    public static VoiceCommand proposal(String result) {
        try {
            Action a=Action.valueOf(result.trim().toUpperCase(Locale.ROOT));
            return a==Action.OPEN || a==Action.SEARCH ? unknown():new VoiceCommand(a,"");
        } catch(IllegalArgumentException ignored) { return unknown(); }
    }

    public static VoiceCommand unknown() { return new VoiceCommand(Action.UNKNOWN,""); }

    public List<Integer> matches(List<String> names) {
        List<Integer> exact=new ArrayList<>(), partial=new ArrayList<>();
        if(query.isBlank())return exact;
        String key=alias(query);
        for(int i=0;i<names.size();i++){
            String name=alias(normalize(names.get(i)));
            if(name.equals(key))exact.add(i);
            if(name.contains(key))partial.add(i);
        }
        return action==Action.OPEN && !exact.isEmpty()?exact:partial;
    }

    public boolean exact(String label) { return alias(normalize(label)).equals(alias(query)); }

    private static String alias(String name) {
        return switch(name) {
            case "واتساب","واتس اب","واتس اب مسنجر" -> "whatsapp";
            case "يوتيوب","يو تيوب" -> "youtube";
            case "سبوتيفاي" -> "spotify";
            case "تيليجرام","تليجرام" -> "telegram";
            case "كروم" -> "chrome";
            case "جيمني","جيميناي" -> "gemini";
            default -> name;
        };
    }
}
