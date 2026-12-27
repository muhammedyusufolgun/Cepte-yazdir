package com.olgun.cepteyazdir;

import android.graphics.*;
import android.text.*;
import java.io.IOException;
import java.util.*;

final class SpreadsheetPrintLayout {
    private final ArrayList<Page> pages=new ArrayList<>();
    private final TextPaint text=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int margin=18, labelWidth=38, header=24, heading=30;
    private final int width, height;
    private static final class GridRow {
        final int number,height;
        final StaticLayout[] cells;
        GridRow(int n,int h,StaticLayout[] c){number=n;height=h;cells=c;}
    }
    private static final class Page {
        final String name;
        final List<Integer> columns;
        final int cellWidth;
        final ArrayList<GridRow> rows=new ArrayList<>();
        Page(String n,List<Integer> c,int w){name=n;columns=c;cellWidth=w;}
    }
    SpreadsheetPrintLayout(OfficeDocument office,Rect rect,Runnable check)throws IOException{
        width=rect.width()-2*margin;height=rect.height()-2*margin;
        if(width<labelWidth+55||height<130)throw new IOException("Kağıt çok küçük");
        text.setTextSize(10);text.setColor(Color.BLACK);
        int count=Math.max(1,(width-labelWidth)/96);
        for(OfficeDocument.Sheet sheet:office.sheets){
            check.run();
            TreeSet<Integer> used=new TreeSet<>();
            for(TreeMap<Integer,String> row:sheet.rows.values())used.addAll(row.keySet());
            ArrayList<Integer> columns=new ArrayList<>(used);
            if(columns.isEmpty())columns.add(0);
            for(int first=0;first<columns.size();first+=count){
                List<Integer> group=new ArrayList<>(columns.subList(first,Math.min(first+count,columns.size())));
                int cellWidth=(width-labelWidth)/group.size();
                Page page=new Page(sheet.name,group,cellWidth);append(page);
                int remain=height-heading-header;
                for(Map.Entry<Integer,TreeMap<Integer,String>> row:sheet.rows.entrySet()){
                    check.run();
                    String[] values=new String[group.size()];boolean any=false;
                    for(int i=0;i<group.size();i++){values[i]=row.getValue().get(group.get(i));any|=values[i]!=null;}
                    if(!any)continue;
                    StaticLayout[] layouts=new StaticLayout[group.size()];
                    int rowHeight=24;
                    for(int i=0;i<values.length;i++){
                        if(values[i]==null)continue;
                        layouts[i]=StaticLayout.Builder.obtain(values[i],0,values[i].length(),text,cellWidth-12)
                            .setIncludePad(false).setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
                        rowHeight=Math.max(rowHeight,layouts[i].getHeight()+10);
                    }
                    if(rowHeight>height-heading-header)throw new IOException("Bir Excel hücresi sayfaya sığmıyor. PDF olarak kaydedin.");
                    if(rowHeight>remain){page=new Page(sheet.name,group,cellWidth);append(page);remain=height-heading-header;}
                    page.rows.add(new GridRow(row.getKey()+1,rowHeight,layouts));remain-=rowHeight;
                }
            }
        }
        if(pages.isEmpty())throw new IOException("Yazdırılabilir Excel sayfası yok");
    }
    private void append(Page page)throws IOException{if(pages.size()>=1500)throw new IOException("Çok fazla baskı sayfası");pages.add(page);}
    int size(){return pages.size();}
    private static String column(int idx){
        StringBuilder b=new StringBuilder();int n=idx+1;
        while(n>0){n--;b.insert(0,(char)('A'+n%26));n/=26;}
        return b.toString();
    }
    private void cell(Canvas canvas,float x,float y,int w,int h,String label,boolean shade){
        if(shade){paint.setColor(0xffeef2f6);paint.setStyle(Paint.Style.FILL);canvas.drawRect(x,y,x+w,y+h,paint);}
        paint.setColor(0xff9ca3af);paint.setStrokeWidth(.65f);paint.setStyle(Paint.Style.STROKE);canvas.drawRect(x,y,x+w,y+h,paint);
        if(label!=null){paint.setStyle(Paint.Style.FILL);paint.setColor(Color.BLACK);paint.setTextSize(10);canvas.save();canvas.clipRect(x+2,y+2,x+w-2,y+h-2);canvas.drawText(label,x+5,y+15,paint);canvas.restore();}
    }
    void drawPage(int index,Canvas c,Rect rect){
        Page page=pages.get(index);float left=rect.left+margin,top=rect.top+margin;
        c.save();c.clipRect(rect);
        paint.setStyle(Paint.Style.FILL);paint.setColor(Color.BLACK);paint.setTextSize(13);paint.setFakeBoldText(true);
        c.drawText(page.name,left,top+16,paint);paint.setFakeBoldText(false);
        float y=top+heading;
        cell(c,left,y,labelWidth,header,"#",true);
        for(int i=0;i<page.columns.size();i++)cell(c,left+labelWidth+i*page.cellWidth,y,page.cellWidth,header,column(page.columns.get(i)),true);
        y+=header;
        for(GridRow row:page.rows){
            cell(c,left,y,labelWidth,row.height,Integer.toString(row.number),true);
            for(int i=0;i<row.cells.length;i++){
                float x=left+labelWidth+i*page.cellWidth;
                cell(c,x,y,page.cellWidth,row.height,null,false);
                if(row.cells[i]!=null){c.save();c.clipRect(x+5,y+4,x+page.cellWidth-5,y+row.height-4);c.translate(x+6,y+5);row.cells[i].draw(c);c.restore();}
            }
            y+=row.height;
        }
        c.restore();
    }
}
