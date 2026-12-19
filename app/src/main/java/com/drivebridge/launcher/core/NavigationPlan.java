package com.drivebridge.launcher.core;

import java.util.Set;
import java.util.function.Function;

/** Immutable review snapshot. Only a catalog entry can supply a launch target. */
public record NavigationPlan(VoiceCommand command, Provider provider, Kind kind, String query, Place place) {
    public static final String GOOGLE_MAPS="com.google.android.apps.maps";
    public static final String EV_SEARCH="EV charging stations near me";
    public enum Kind { DIRECTIONS, SHOW_ADDRESS, SEARCH }
    public record Provider(String key,String packageName,String label) {}
    public record Result(NavigationPlan plan,String error) {
        static Result failure(String error) { return new Result(null,error); }
    }

    public enum Place {
        HOME("Home","place_home"), WORK("Work","place_work");
        public final String title, key;
        Place(String title,String key) { this.title=title; this.key=key; }

        public VoiceCommand command() {
            return new VoiceCommand(VoiceCommand.Action.NAVIGATE,title);
        }

        static Place match(String text) {
            return switch(VoiceCommand.normalize(text)) {
                case "home","my home","البيت","بيتي","المنزل","منزلي","الدار" -> HOME;
                case "work","my work","the office","الشغل","العمل","الدوام","المكتب" -> WORK;
                default -> null;
            };
        }
    }

    private static final Set<String> EXPLICIT_GOOGLE=Set.of("google maps","خرائط جوجل","خرائط غوغل","خرائط قوقل");
    private static final Set<String> MAPS=Set.of("map","maps","الخرائط","خرائط");

    public static boolean handles(VoiceCommand command) {
        return command.action()==VoiceCommand.Action.NAVIGATE ||
                (command.action()==VoiceCommand.Action.IN_APP &&
                        (MAPS.contains(command.appName()) || EXPLICIT_GOOGLE.contains(command.appName())));
    }

    public static VoiceCommand charging() {
        return new VoiceCommand(VoiceCommand.Action.IN_APP,"maps\n"+EV_SEARCH);
    }

    /** Keep address spelling, numbers and punctuation. Reject hidden line and direction changes. */
    public static boolean valid(String text) {
        return text!=null && text.length()<=160 && text.codePoints().anyMatch(Character::isLetterOrDigit)
                && text.codePoints().noneMatch(c->Character.isISOControl(c)
                    || c==0x2028 || c==0x2029 || (c>=0x202a && c<=0x202e)
                    || (c>=0x2066 && c<=0x2069) || (c>=0xd800 && c<=0xdfff));
    }

    public static Result resolve(VoiceCommand command, String selection, Provider selected, Provider google,
                                 Function<Place,String> saved) {
        if(!handles(command))return Result.failure("Unsupported map command.");
        boolean route=command.action()==VoiceCommand.Action.NAVIGATE;
        Place place=route?Place.match(command.payload()):null;
        String text=place==null?command.payload():saved.apply(place);
        if(!valid(text))return Result.failure(place==null?"Check the destination and try again."
                :"Set "+place.title+" in Launcher settings on the phone.");
        // Never share a destination with another app just because a configured app disappeared.
        boolean useGoogle=selection==null || EXPLICIT_GOOGLE.contains(command.appName());
        Provider provider=useGoogle?google:selected;
        if(useGoogle && (google==null || !GOOGLE_MAPS.equals(google.packageName())))
            return Result.failure("Google Maps is unavailable. Choose a navigation app in Settings.");
        if(!useGoogle && (selected==null || !selection.equals(selected.key())))
            return Result.failure("Selected navigation app unavailable. Choose another in Settings.");
        Kind kind=!route?Kind.SEARCH:GOOGLE_MAPS.equals(provider.packageName())?Kind.DIRECTIONS:Kind.SHOW_ADDRESS;
        return new Result(new NavigationPlan(command,provider,kind,text.strip(),place),null);
    }

    public String prompt() {
        String where=GOOGLE_MAPS.equals(provider.packageName())?"Google Maps":provider.label();
        return switch(kind) {
            case DIRECTIONS -> "Start directions in Google Maps?";
            case SHOW_ADDRESS -> "Show address in "+where+"? Start guidance in the app.";
            case SEARCH -> "Search in "+where+"?";
        };
    }

    public String button() {
        return switch(kind) {
            case DIRECTIONS -> "Start";
            case SHOW_ADDRESS -> "Show";
            case SEARCH -> "Search";
        };
    }

    /** Encode the query once using the platform URI encoder. Never interpret it as a URI. */
    public String uri(Function<String,String> encode) {
        String encoded=encode.apply(query);
        return kind==Kind.DIRECTIONS?"google.navigation:q="+encoded+"&mode=d":"geo:0,0?q="+encoded;
    }

    @Override public String toString() { return "NavigationPlan["+kind+"]"; }
}
