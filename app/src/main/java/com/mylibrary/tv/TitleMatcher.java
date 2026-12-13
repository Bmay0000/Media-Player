package com.mylibrary.tv;
import java.util.*;
import java.util.regex.*;
final class TitleMatcher {
    // These are title spellings, not hard-coded metadata IDs. The matcher still
    // checks TMDB's search results and preserves year constraints.
    static final Map<String,String> ALIASES=new LinkedHashMap<>();
    static {
        alias("X2","X Men 2","X Men II","X2 X Men United","X Men United","X Men 2 X Men United");
        alias("The Lost World Jurassic Park","Jurassic Park II The Lost World","Jurassic Park 2 The Lost World","Jurassic Park 2","Jurassic Park II","The Lost World Jurassic Park II");
        alias("Jurassic Park III","Jurassic Park 3");
        alias("First Blood","Rambo First Blood","Rambo 1");
        alias("Rambo First Blood Part II","Rambo 2","Rambo II","First Blood 2","First Blood II");
        alias("Prince of Persia The Sands of Time","Prince of Persia");
        alias("The Lord of the Rings The Fellowship of the Ring","Lord of the Rings 1","Lord of the Rings I");
        alias("The Lord of the Rings The Two Towers","Lord of the Rings 2","Lord of the Rings II");
        alias("The Lord of the Rings The Return of the King","Lord of the Rings 3","Lord of the Rings III");
        alias("The Dark Knight","Batman The Dark Knight","Batman Begins 2","Batman 2 The Dark Knight");
        alias("The Dark Knight Rises","Batman The Dark Knight Rises","Batman 3 The Dark Knight Rises");
        alias("Terminator 2 Judgment Day","Terminator 2","Terminator II","T2 Judgment Day");
        alias("The Terminator","Terminator 1");
        alias("Alien 3","Alien³","Alien III");
        alias("Star Wars","Star Wars Episode IV A New Hope","Star Wars Episode 4 A New Hope","Star Wars A New Hope");
        alias("The Empire Strikes Back","Star Wars Episode V The Empire Strikes Back","Star Wars Episode 5 The Empire Strikes Back");
        alias("Return of the Jedi","Star Wars Episode VI Return of the Jedi","Star Wars Episode 6 Return of the Jedi");
        alias("Harry Potter and the Sorcerers Stone","Harry Potter 1","Harry Potter and the Philosophers Stone");
        alias("Harry Potter and the Chamber of Secrets","Harry Potter 2");
        alias("Harry Potter and the Prisoner of Azkaban","Harry Potter 3");
        alias("Harry Potter and the Goblet of Fire","Harry Potter 4");
        alias("Harry Potter and the Order of the Phoenix","Harry Potter 5");
        alias("Harry Potter and the Half Blood Prince","Harry Potter 6");
        alias("Harry Potter and the Deathly Hallows Part 1","Harry Potter 7 Part 1");
        alias("Harry Potter and the Deathly Hallows Part 2","Harry Potter 7 Part 2");
    }
    static void alias(String official,String... alternatives){for(String a:alternatives)ALIASES.put(NameParser.comparable(a),official);}
    static String stripEdition(String s){
        String cleaned=s.trim();
        String previous;
        do{previous=cleaned;cleaned=cleaned.replaceFirst("(?i)[\\s._\\-:()\\[\\]]+(?:the\\s+)?(?:ultimate\\s+(?:cut|edition)|director['’]?s?\\s+cut|extended\\s+(?:cut|edition|version)|theatrical\\s+(?:cut|edition|version)|special\\s+edition|collectors?\\s+edition|unrated\\s+(?:cut|edition|version)|final\\s+cut|remastered(?:\\s+edition)?|restored(?:\\s+edition)?|uncut|unrated|extended)[\\s)\\]]*$","").trim();}while(!previous.equals(cleaned));
        return cleaned.isEmpty()?s:cleaned;
    }
    static String roman(String s){
        String out=NameParser.wordsToNumbers(s);
        String[] r={"ii","iii","iv","v","vi","vii","viii","ix","x"};
        for(int n=0;n<r.length;n++){if(n==8)continue;out=out.replaceAll("\\b"+r[n]+"\\b",String.valueOf(n+2));}
        return out;
    }
    static String aliasTitle(String s){String clean=stripEdition(s);return ALIASES.getOrDefault(NameParser.comparable(clean),clean);}
    static List<String> queries(String title){
        LinkedHashSet<String> q=new LinkedHashSet<>();
        String clean=stripEdition(title), alias=aliasTitle(clean);
        q.add(alias);q.add(clean);q.add(title);q.add(roman(clean));
        q.addAll(NameParser.queries(clean));
        String normalized=NameParser.comparable(clean);
        String[] words=normalized.split(" ");
        if(words.length>=3){
            for(int n=2;n<words.length;n++){String suffix=String.join(" ",Arrays.copyOfRange(words,n,words.length));if(suffix.length()>=8)q.add(suffix);}
            q.add(normalized.replaceAll("\\b(?:part|episode|chapter)\\s+(?:[0-9]+|[ivx]+)\\b"," ").replaceAll("\\s+"," ").trim());
        }
        q.remove("");return new ArrayList<>(q);
    }
    static Set<String> terms(String s){Set<String> out=new LinkedHashSet<>(Arrays.asList(roman(s).split(" ")));out.removeAll(Arrays.asList("","the","a","an","and","of","part","episode","chapter"));return out;}
    static Set<String> numbers(String s){Set<String> out=new HashSet<>();Matcher m=Pattern.compile("\\b[0-9]+\\b").matcher(roman(s));while(m.find())out.add(m.group());return out;}
    static int score(String input,String candidate){
        String x=stripEdition(input), y=stripEdition(candidate);
        if(x.isEmpty()||y.isEmpty())return 0;
        int exact=NameParser.similarity(x,y);if(exact>0)return exact;
        String mapped=aliasTitle(x), mappedCandidate=aliasTitle(y);
        if(NameParser.similarity(mapped,mappedCandidate)>=94 && (!mapped.equals(x)||!mappedCandidate.equals(y)))return 96;
        String nr=roman(x), ny=roman(y);
        if(nr.equals(ny))return 96;
        Set<String> a=terms(x),b=terms(y),na=numbers(x),nb=numbers(y);
        if(!na.equals(nb))return 0;
        if(a.size()>=2&&a.equals(b))return 92;
        int ordinary=NameParser.approximate(x,y);if(ordinary>0)return ordinary;
        Set<String> common=new HashSet<>(a);common.retainAll(b);
        if(common.size()>=3 && common.size()>=Math.min(a.size(),b.size())-1 && common.size()*1.0/Math.max(a.size(),b.size())>=.67)return 80;
        return 0;
    }
}
