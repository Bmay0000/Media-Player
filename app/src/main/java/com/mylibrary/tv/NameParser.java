package com.mylibrary.tv;
import java.util.Locale;
import java.util.regex.*;
final class NameParser {
    static final Pattern EP=Pattern.compile("(?i)(?:\\b|_)[sS](\\d{1,2})[ ._-]*[eE](\\d{1,3})(?:\\b|_|[eE])|(?:\\b|_)(\\d{1,2})x(\\d{1,3})(?:\\b|_)");
    static final Pattern YEAR=Pattern.compile("(?<!\\d)(19\\d{2}|20\\d{2})(?!\\d)");
    static final Pattern SEASON=Pattern.compile("(?i)^(?:season|series|s)[ ._-]*(\\d{1,2})$");
    static final Pattern EPONLY=Pattern.compile("(?i)^(?:episode|ep|e)[ ._-]*(\\d{1,3})(?:\\b|_)");
    static final Pattern JUNK=Pattern.compile("(?i)(?:^|[ ._\\-\\[(])(?:480p|720p|1080[pi]|2160p|4k|uhd|bluray|blu-ray|bdrip|brrip|web[ ._-]?dl|webrip|hdtv|dvdrip|x26[45]|h[ .]?26[45]|hevc|av1|hdr10\\+?|hdr|dv|remux|proper|repack|aac|dts)(?=$|[ ._\\-\\])])");
    static boolean video(String n){return n.toLowerCase(Locale.ROOT).matches(".*\\.(mkv|mp4|m4v|avi|mov|webm|ts|m2ts|mpg|mpeg|wmv|flv|3gp)$")&&!n.toLowerCase(Locale.ROOT).matches(".*(?:^|[ ._-])(?:sample|trailer)(?:[ ._-]).*");}
    static String clean(String s){return s.replaceAll("[._]+"," ").replaceAll("[()\\[\\]]"," ").replaceAll("\\s+"," ").replaceAll("^[ -]+|[ -]+$","").trim();}
    static String norm(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
    static final class Parsed {
        String title, year; int season, episode; boolean tv;
        String key(){return (tv?"tv:":"movie:")+norm(title)+":"+year;}
    }
    static Parsed parse(String file,String parent,String grand){
        Parsed p=new Parsed(); p.year=""; p.season=-1;p.episode=-1;
        String base=file.replaceFirst("\\.[^.]+$", "");
        // Normalize separators for episode regex, retaining the title boundary.
        String work=base.replace('_',' ').replace('.',' '); Matcher e=EP.matcher(work); String title=work;
        if(e.find()){p.tv=true;p.season=Integer.parseInt(e.group(1)!=null?e.group(1):e.group(3));p.episode=Integer.parseInt(e.group(2)!=null?e.group(2):e.group(4));title=work.substring(0,e.start());}
        else {Matcher s=SEASON.matcher(parent==null?"":parent);Matcher ep=EPONLY.matcher(work);if(s.matches()&&ep.find()){p.tv=true;p.season=Integer.parseInt(s.group(1));p.episode=Integer.parseInt(ep.group(1));title=grand;}}
        if(p.tv&&clean(title==null?"":title).isEmpty()){title=parent; if(SEASON.matcher(parent==null?"":parent).matches()) title=grand;}
        if(title==null)title="";
        Matcher junk=JUNK.matcher(title);if(junk.find())title=title.substring(0,junk.start());
        Matcher y=YEAR.matcher(title);int yearStart=-1;while(y.find()){if(y.start()>0){p.year=y.group(1);yearStart=y.start();}}if(yearStart>0)title=title.substring(0,yearStart);
        p.title=clean(title);if(p.title.isEmpty())p.title=clean(base);return p;
    }
}
