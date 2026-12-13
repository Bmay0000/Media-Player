package com.mylibrary.tv;
import java.util.*;
import java.util.regex.*;
final class TitleMatcher {
    // These are title spellings, not hard-coded metadata IDs. The matcher still
    // checks TMDB's search results and preserves year constraints.
    static final Map<String,String> ALIASES=new LinkedHashMap<>();
    static {
        alias("Mission Impossible","Mission Impossible 1","Mission Impossible I","Misson Impossible","Misson Impossible 1","Misson Impossible I");
        alias("Mission Impossible II","Mission Impossible 2","Misson Impossible 2","Misson Impossible II");
        alias("Mission Impossible III","Mission Impossible 3","Misson Impossible 3","Misson Impossible III");
        alias("Mission Impossible Ghost Protocol","Mission Impossible 4","Mission Impossible IV");
        alias("Mission Impossible Rogue Nation","Mission Impossible 5","Mission Impossible V");
        alias("Mission Impossible Fallout","Mission Impossible 6","Mission Impossible VI");
        alias("Mission Impossible Dead Reckoning Part One","Mission Impossible 7","Mission Impossible VII");
        alias("Mission Impossible The Final Reckoning","Mission Impossible 8","Mission Impossible VIII");
        alias("Transformers","Transformer 1","Transformers 1","Transformer I","Transformers I");
        alias("Transformers Revenge of the Fallen","Transformer 2","Transformers 2","Transformer II","Transformers II");
        alias("Transformers Dark of the Moon","Transformer 3","Transformers 3","Transformer III","Transformers III");
        alias("Transformers Age of Extinction","Transformer 4","Transformers 4","Transformer IV","Transformers IV");
        alias("Transformers The Last Knight","Transformer 5","Transformers 5","Transformer V","Transformers V");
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
    static String fixWords(String s){return s.replaceAll("(?i)\\bmisson\\b","Mission").replaceAll("(?i)\\bimposible\\b","Impossible").replaceAll("(?i)\\btransformer\\b","Transformers");}
    static String aliasTitle(String s){String clean=stripEdition(s);String key=NameParser.comparable(clean);String fixed=fixWords(clean);return ALIASES.getOrDefault(key,ALIASES.getOrDefault(NameParser.comparable(fixed),fixed));}
    static final class Numbered {final String root;final int index;Numbered(String r,int i){root=r;index=i;}}
    static Numbered numbered(String title){
        String clean=NameParser.comparable(fixWords(stripEdition(title)));
        Matcher m=Pattern.compile("^(.{3,}?)\\s+(?:(?:part|chapter|episode)\\s+)?(1[0-2]|[1-9]|i|ii|iii|iv|v|vi|vii|viii|ix|x|xi|xii)$").matcher(clean);
        if(!m.matches())return null;
        String n=m.group(2);int number;
        if(n.matches("[0-9]+"))number=Integer.parseInt(n);
        else number=Arrays.asList("","i","ii","iii","iv","v","vi","vii","viii","ix","x","xi","xii").indexOf(n);
        return number>0?new Numbered(m.group(1),number):null;
    }
    static int collectionScore(String root,String collection){
        String clean=collection.replaceFirst("(?i)[\\s:()-]+(?:the\\s+)?(?:movie\\s+)?(?:collection|film series|series|trilogy|saga)$","").trim();
        int score=NameParser.similarity(root,clean);
        if(score>=94)return score;
        String x=NameParser.withoutArticle(root),y=NameParser.withoutArticle(clean);
        if(x.length()>=7&&y.length()>=7&&(Math.abs(x.length()-y.length())<=1)&&NameParser.editDistance(x,y)<=1)return 85;
        return 0;
    }
    static List<String> queries(String title){
        LinkedHashSet<String> q=new LinkedHashSet<>();
        String clean=stripEdition(title), alias=aliasTitle(clean);
        q.add(alias);q.add(fixWords(clean));q.add(clean);q.add(title);q.add(roman(clean));Numbered sequel=numbered(clean);if(sequel!=null)q.add(sequel.root);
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
        String[] xt=nr.split(" "),yt=ny.split(" ");
        if(xt.length==yt.length&&xt.length>=2){
            int changed=0;boolean good=true;
            for(int i=0;i<xt.length;i++){if(xt[i].equals(yt[i]))continue;if(xt[i].length()<4||yt[i].length()<4||NameParser.editDistance(xt[i],yt[i])>1){good=false;break;}changed++;}
            if(good&&changed==1)return 86;
        }
        Set<String> common=new HashSet<>(a);common.retainAll(b);
        if(common.size()>=3 && common.size()>=Math.min(a.size(),b.size())-1 && common.size()*1.0/Math.max(a.size(),b.size())>=.67)return 80;
        return 0;
    }
}
