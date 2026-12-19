package com.drivebridge.launcher.core;

import java.util.Locale;
import java.util.List;
import java.util.ArrayList;

/** Explicit commands run locally. Model answers can only nominate a visible action for review. */
public record VoiceCommand(Action action, String query) {
    public enum Action { HOME, APPS, FAVORITES, OPTIONS, SETTINGS, MAP, PHONE, PHONE_REVIEW, MUSIC,
        PREVIOUS, NEXT, PLAY, PAUSE, TOGGLE_PLAYBACK, SPLIT, NOTIFICATIONS, OPEN, SEARCH, NAVIGATE, IN_APP, UNKNOWN }

    public static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[\\u064B-\\u065F\\u0640]", "")
            .replaceAll("[أإآ]", "ا").replace('ى','ي')
            .replaceAll("[\\p{Punct}،؟؛]+", " ").trim().replaceAll("\\s+", " ");
    }

    private static final java.util.regex.Pattern ROUTE=java.util.regex.Pattern.compile(
        "^(?:please |لو سمحت )?(?:navigate to|drive to|take me to|(?:give me )?directions to|start (?:a )?trip to|"
        +"(?:ابدا|ابداء|ابدء|ابدأ|إبدأ|إبداء|أبدأ|ابدألي) (?:رحلة|رحله|الملاحة|التنقل) (?:الى|الي|إلى|إلي|ل)|"
        +"(?:خ[ذد]ني|ودّ?يني|وصّ?لني|بدي [أا]روح) (?:[اإ]ل[ىي]|على|ع)) +(.+)$",
        java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern IN_APP=java.util.regex.Pattern.compile(
        "^(?:please |لو سمحت )?(?:search (?:in|inside) (.+?) for |(?:[اإ]بحث|دور(?:لي| لي)?) (?:في|داخل|على) (?:تطبيق )?(.+?) عن )(.+)$",
        java.util.regex.Pattern.CASE_INSENSITIVE);

    private static final java.util.regex.Pattern NEARBY=java.util.regex.Pattern.compile(
        "^(?:where is |find |show me |وين |اين |أين |ابحث عن |دور(?:لي| لي)? على )"
        +"((?:the nearest |nearest |nearby |أقرب |اقرب ).+)$",
        java.util.regex.Pattern.CASE_INSENSITIVE);

    public String appName() { return action==Action.IN_APP?query.substring(0,query.indexOf('\n')):""; }
    public String payload() { return action==Action.IN_APP?query.substring(query.indexOf('\n')+1):query; }

    public static VoiceCommand parse(String raw) {
        if(raw==null || raw.length()>160 || raw.chars().anyMatch(Character::isISOControl))return unknown();
        String phrase=raw.trim().replaceAll(" +"," ");
        String local=normalize(phrase).replaceFirst("^(please |لو سمحت )","");
        // Keep contact and dial requests out of model inference, app search and saved commands.
        // This action only reviews opening the chosen app. Never retain the spoken name or digits.
        String s=local.replaceFirst("( please| من فضلك)$","");
        if (s.matches("(?:call|dial|اتصل|اتصلي|اتصللي|رن علي|رن ع|دق علي)(?: .+)?")
                || s.startsWith("phone ")
                || s.matches("(?:(?:open|show|افتح|اعرض) )?(?:contacts|جهات الاتصال|الاسماء)")) {
            return new VoiceCommand(Action.PHONE_REVIEW, "");
        }
        switch(local) {
            case "وديني عالبيت","خذني عالبيت","خدني عالبيت","روح عالبيت","بدي اروح عالبيت",
                    "take me home","navigate home","drive home" -> {return NavigationPlan.Place.HOME.command();}
            case "وديني عالشغل","وديني عالدوام","خذني عالشغل","خدني عالشغل","بدي اروح عالشغل",
                    "take me to the office" -> {return NavigationPlan.Place.WORK.command();}
            case "find a charger","find ev charging","find charging stations","ev charging",
                    "محطات الشحن","اقرب محطة شحن","وين في محطة شحن","دورلي علي محطة شحن",
                    "ابحث عن محطة شحن","ابحث عن محطات الشحن" -> {return NavigationPlan.charging();}
        }
        var route=ROUTE.matcher(phrase);
        if(route.matches() && !normalize(route.group(1)).isEmpty())
            return new VoiceCommand(Action.NAVIGATE,route.group(1));
        var inside=IN_APP.matcher(phrase);
        if(inside.matches()){
            String name=normalize(inside.group(1)!=null?inside.group(1):inside.group(2));
            if(name.isEmpty() || normalize(inside.group(3)).isEmpty())return unknown();
            return new VoiceCommand(Action.IN_APP,name+"\n"+inside.group(3));
        }
        var nearby=NEARBY.matcher(phrase);
        if(nearby.matches())return new VoiceCommand(Action.IN_APP,"maps\n"+nearby.group(1));
        if(s.isEmpty() || s.length()>160) return unknown();
        String q=s.replaceFirst("^(open |launch |افتح(?:لي| لي)? |شغل تطبيق )(تطبيق )?","");
        Action a=switch(q) {
            case "go home","home","الرئيسية","الشاشة الرئيسية","ارجع للرئيسية" -> Action.HOME;
            case "apps","all apps","show apps","التطبيقات","قائمة التطبيقات","اعرض التطبيقات" -> Action.APPS;
            case "اعرض المفضلة","المفضله","favorites","favourites","المفضلة" -> Action.FAVORITES;
            case "options","الخيارات" -> Action.OPTIONS;
            case "settings","الاعدادات" -> Action.SETTINGS;
            case "map","maps","navigation","الخرائط","الملاحة" -> Action.MAP;
            case "phone","dialer","الهاتف","الاتصال" -> Action.PHONE;
            case "music","music player","الموسيقي","مشغل الموسيقي" -> Action.MUSIC;
            case "previous song","previous track","previous","الاغنية السابقة","الاغنيه السابقه",
                    "الاغنية اللي قبلها","الاغنيه اللي قبلها","المقطع السابق","السابق" -> Action.PREVIOUS;
            case "الاغنيه التاليه","الاغنية اللي بعدها","next","next song","next track","الاغنية التالية","التالي","المقطع التالي" -> Action.NEXT;
            case "شغل الاغاني","شغل الموسيقا","play","play music","resume music","شغل الموسيقي","استئناف" -> Action.PLAY;
            case "وقف الموسيقي","وقف الاغاني","pause","pause music","اوقف الموسيقي","ايقاف مؤقت" -> Action.PAUSE;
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

    /** A model may extract a literal span, never invent a destination or package. */
    public static VoiceCommand reviewed(String raw,String result) {
        if(raw==null || result==null || raw.length()>160 || result.length()>200
                || raw.chars().anyMatch(Character::isISOControl))return unknown();
        String answer=result.trim();
        if(answer.chars().anyMatch(Character::isISOControl))return unknown();
        if(!answer.contains("|"))return proposal(answer);
        int bar=answer.indexOf('|');
        String arg=answer.substring(bar+1).trim();
        if(bar!=answer.lastIndexOf('|') || normalize(arg).isEmpty() || !raw.contains(arg))return unknown();
        return switch(answer.substring(0,bar).trim()) {
            case "NAVIGATE" -> new VoiceCommand(Action.NAVIGATE,arg);
            case "PLACES" -> new VoiceCommand(Action.IN_APP,"maps\n"+arg);
            case "OPEN" -> new VoiceCommand(Action.OPEN,normalize(arg));
            default -> unknown();
        };
    }

    public static boolean confirmed(String reply) {
        return reply!=null && java.util.Set.of("start","yes","confirm","ابدا","نعم","تاكيد","انطلق","اكد","تمام")
                .contains(normalize(reply));
    }

    public static VoiceCommand proposal(String result) {
        try {
            Action a=Action.valueOf(result.trim().toUpperCase(Locale.ROOT));
            return a==Action.PHONE_REVIEW || a==Action.TOGGLE_PLAYBACK || a==Action.OPEN || a==Action.SEARCH || a==Action.IN_APP || a==Action.NAVIGATE ? unknown():new VoiceCommand(a,"");
        } catch(IllegalArgumentException ignored) { return unknown(); }
    }

    public static VoiceCommand unknown() { return new VoiceCommand(Action.UNKNOWN,""); }

    public List<Integer> matches(List<String> names) {
        List<Integer> exact=new ArrayList<>(), partial=new ArrayList<>();
        if (AppSearch.normalize(query).isEmpty()) return exact;
        AppSearch.Query lookup = AppSearch.compile(query);
        for (int i = 0; i < names.size(); i++) {
            String name = normalize(names.get(i));
            if (AppSearch.sameName(name, query)) exact.add(i);
            if (lookup.matchesIndexed(AppSearch.index(name, ""))) partial.add(i);
        }
        return action == Action.OPEN && !exact.isEmpty() ? exact : partial;
    }

    public boolean exact(String label) { return AppSearch.sameName(normalize(label), query); }
}
