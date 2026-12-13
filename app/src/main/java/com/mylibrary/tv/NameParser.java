package com.mylibrary.tv;
import java.util.Locale;
import java.util.regex.*;
final class NameParser {
    static final Pattern EP=Pattern.compile("(?i)(?:\\b|_)[sS](\\d{1,2})[ ._-]*[eE](\\d{1,3})(?:\\b|_|[eE])|(?:\\b|_)(\\d{1,2})x(\\d{1,3})(?:\\b|_)");
    static final Pattern YEAR=Pattern.compile("(?<!\\d)(19\\d{2}|20\\d{2})(?!\\d)");
    static final Pattern SEASON=Pattern.compile("(?i)^(?:season|series|s)[ ._-]*(\\d{1,2})$");
    static final Pattern EPONLY=Pattern.compile("(?i)^(?:episode|ep|e)[ ._-]*(\\d{1,3})(?:\\b|_)");
    static final Pattern JUNK=Pattern.compile("(?i)(?:^|[ ._\\-\\[(])(?:480p|576p|720p|1080[pi]|2160p|4320p|4k|uhd|bluray|blu-ray|bdrip|brrip|web[ ._-]?dl|webrip|hdtv|dvdrip|x26[45]|h[ .]?26[45]|hevc|av1|hdr10\\+?|hdr|dv|remux|proper|repack|aac|dts|ddp[0-9]*|dd[0-9]*|10bit|8bit|amzn|nf|dsnp|hmax|atvp|criterion|ultimate[ ._-]*(?:cut|edition)|extended|unrated|directors[ ._-]*cut|theatrical[ ._-]*cut|dual[ ._-]*audio|multi[ ._-]*audio)(?=$|[ ._\\-\\])])");
    static boolean video(String n){return n.toLowerCase(Locale.ROOT).matches(".*\\.(mkv|mp4|m4v|avi|mov|webm|ts|m2ts|mpg|mpeg|wmv|flv|3gp)$")&&!n.toLowerCase(Locale.ROOT).matches(".*(?:^|[ ._-])(?:sample|trailer)(?:[ ._-]).*");}
    static String clean(String s){return s.replaceAll("[._]+"," ").replaceAll("[()\\[\\]]"," ").replaceAll("\\s+"," ").replaceAll("^[ -]+|[ -]+$","").trim();}
    static String norm(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
    static String comparable(String s){return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replace("&"," and ").replaceAll("['’]","").replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
    static String compact(String s){return comparable(s).replace(" ","");}
    static String withoutArticle(String s){return comparable(s).replaceFirst("^(?:the|a|an) ","").replaceFirst(",? (?:the|a|an)$","");}
    static java.util.List<String> queries(String title){java.util.LinkedHashSet<String> q=new java.util.LinkedHashSet<>();q.add(title);String stripped=title.replaceFirst("(?i)\\s+(?:US|UK|AU|CA|NZ)$","").trim();if(!stripped.isEmpty())q.add(stripped);q.add(wordsToNumbers(title));String article=title.replaceFirst("(?i)^(.+),\\s*(The|A|An)$","$2 $1");q.add(article);q.add(title.replace('&',' ').replaceAll("\\s+"," ").trim());String[] tokens=comparable(title).split(" ");if(tokens.length>=3){q.add(String.join(" ",java.util.Arrays.copyOfRange(tokens,1,tokens.length)));q.add(String.join(" ",java.util.Arrays.copyOfRange(tokens,0,tokens.length-1)));}q.remove("");return new java.util.ArrayList<>(q);}
    static String wordsToNumbers(String s){String out=comparable(s);String[] words={"zero","one","two","three","four","five","six","seven","eight","nine","ten","eleven","twelve","thirteen","fourteen","fifteen","sixteen","seventeen","eighteen","nineteen","twenty","thirty","forty","fifty","sixty","seventy","eighty","ninety"};for(int i=0;i<words.length;i++)out=out.replaceAll("\\b"+words[i]+"\\b",String.valueOf(i<20?i:20+(i-20)*10));return out;}
    static int similarity(String input,String candidate){String x=comparable(input),y=comparable(candidate);if(x.isEmpty()||y.isEmpty())return 0;if(x.equals(y))return 100;if(compact(x).equals(compact(y)))return 97;if(withoutArticle(x).equals(withoutArticle(y)))return 94;if(wordsToNumbers(x).equals(wordsToNumbers(y)))return 96;return 0;}
    static int approximate(String input,String candidate){
        int exact=similarity(input,candidate);if(exact>0)return exact;
        String x=withoutArticle(wordsToNumbers(input)),y=withoutArticle(wordsToNumbers(candidate));
        if(x.isEmpty()||y.isEmpty())return 0;
        String small=x.length()<=y.length()?x:y,large=x.length()<=y.length()?y:x;
        String[] words=small.split(" "),longWords=large.split(" ");
        if(words.length>=2&&small.length()>=7&&longWords.length<=words.length+5){
            if((" "+large+" ").contains(" "+small+" ")){
                // Do not mistake a numbered sequel for its predecessor.
                String extra=(" "+large+" ").replace(" "+small+" "," ").trim();
                if(!extra.matches(".*\\b(?:[0-9]+|ii|iii|iv|vi|vii|viii|ix|x)\\b.*"))return 80+Math.min(6,words.length);
            }
        }
        if(x.length()>=8&&y.length()>=8&&x.split(" ").length==y.split(" ").length){
            int distance=editDistance(x,y);
            if(distance<=1||distance<=2&&Math.max(x.length(),y.length())>=16)return 80;
        }
        return 0;
    }
    static int editDistance(String a,String b){int[] old=new int[b.length()+1];for(int j=0;j<old.length;j++)old[j]=j;for(int i=1;i<=a.length();i++){int[] next=new int[b.length()+1];next[0]=i;for(int j=1;j<next.length;j++)next[j]=Math.min(Math.min(next[j-1]+1,old[j]+1),old[j-1]+(a.charAt(i-1)==b.charAt(j-1)?0:1));old=next;}return old[b.length()];}
    static final class Parsed {
        String title, year; int season, episode; boolean tv;
        String key(){return (tv?"tv:":"movie:")+norm(title)+":"+year;}
    }
    static Parsed parse(String file,String parent,String grand){
        Parsed p=new Parsed(); p.year=""; p.season=-1;p.episode=-1;
        String base=file.replaceFirst("\\.[^.]+$", "");
        // Normalize separators for episode regex, retaining the title boundary.
        base=base.replaceFirst("^\\s*\\[[^\\]]+\\]\\s*",""); 
        String work=base.replace('_',' ').replace('.',' '); Matcher e=EP.matcher(work); String title=work;
        if(e.find()){p.tv=true;p.season=Integer.parseInt(e.group(1)!=null?e.group(1):e.group(3));p.episode=Integer.parseInt(e.group(2)!=null?e.group(2):e.group(4));title=work.substring(0,e.start());}
        else {Matcher s=SEASON.matcher(parent==null?"":parent);Matcher ep=EPONLY.matcher(work);Matcher numbered=Pattern.compile("^(\\d{1,3})(?:\\s*[-. ]|$)").matcher(work);if(s.matches()){if(ep.find()){p.tv=true;p.season=Integer.parseInt(s.group(1));p.episode=Integer.parseInt(ep.group(1));title=grand;}else if(numbered.find()){p.tv=true;p.season=Integer.parseInt(s.group(1));p.episode=Integer.parseInt(numbered.group(1));title=grand;}}}
        if(p.tv&&clean(title==null?"":title).isEmpty()){title=parent; if(SEASON.matcher(parent==null?"":parent).matches()) title=grand;}
        if(title==null)title="";
        if(!p.tv && title.matches("(?i)^(?:movie|video|feature|main|title[ ._-]*\\d+|\\d{1,3})$") && parent!=null&&!parent.isEmpty()&&!parent.matches("(?i)movies?|videos?|films?"))title=parent;
        Matcher junk=JUNK.matcher(title);if(junk.find())title=title.substring(0,junk.start());
        Matcher y=YEAR.matcher(title);int yearStart=-1;while(y.find()){if(y.start()>0&&title.substring(y.end()).trim().matches("[)\\] -]*")){p.year=y.group(1);yearStart=y.start();}}if(yearStart>0)title=title.substring(0,yearStart);
        p.title=clean(title).replaceFirst("(?i)\\s+(?:\\[?imdb[- ]?tt\\d+\\]?|\\[?tmdb[- ]?\\d+\\]?)$","").trim();if(p.title.isEmpty())p.title=clean(base);return p;
    }
}
