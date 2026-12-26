package com.maxxiewang.hometheater.lite;

import java.util.Comparator;
import java.util.List;

/** Homepage's editorial selection is deterministic, and never claims source counts or refresh dates are popularity. */
final class HomePresentation {
    static boolean eligible(Works.Work w) {
        CatalogClient.Film f=w.primary();
        String shelf=TvShelves.key(f,"");
        return !f.title.isEmpty()&&!w.poster().isEmpty()&&!shelf.isEmpty()&&!shelf.equals("other")&&!shelf.equals("short");
    }
    static Works.Work featured(List<Works.Work> works){
        return works.stream().filter(HomePresentation::eligible).min(Comparator
            .<Works.Work>comparingInt(w->w.primary().site.type==9?0:1)
            .thenComparingInt(w->w.primary().site.type==9?w.primary().rank:Integer.MAX_VALUE)
            .thenComparing(Works.Work::latest,Comparator.reverseOrder())
            .thenComparing(Comparator.comparingInt(Works.Work::sources).reversed())
            .thenComparing(w->w.key)).orElse(null);
    }
    static String label(Works.Work w){
        return w.latest().matches("[0-9]{4}-[0-9]{2}-[0-9]{2}.*")?"最近更新":"目录精选";
    }
    static String meta(Works.Work w){
        CatalogClient.Film f=w.primary();String y=Works.year(f.year);
        StringBuilder b=new StringBuilder();
        if(!y.isEmpty())b.append(y);
        if(!f.category.isEmpty()){if(b.length()>0)b.append("  ·  ");b.append(f.category);}
        if(!f.area.isEmpty()){if(b.length()>0)b.append("  ·  ");b.append(f.area);}
        if(f.site.type==9&&Double.isFinite(f.rating)){if(b.length()>0)b.append("  ·  ");b.append("TMDB ").append(String.format(java.util.Locale.ROOT,"%.1f",f.rating));}
        if(!f.remarks.isEmpty()){if(b.length()>0)b.append("  ·  ");b.append(f.remarks);}
        return b.toString();
    }
    static String cardMeta(Works.Work w){
        CatalogClient.Film f=w.primary();String year=Works.year(f.year);
        if(!f.remarks.isEmpty())return f.remarks;
        if(f.site.type==9&&Double.isFinite(f.rating))return "TMDB "+String.format(java.util.Locale.ROOT,"%.1f",f.rating);
        return year.isEmpty()?f.category:year+(f.category.isEmpty()?"":" · "+f.category);
    }
}
