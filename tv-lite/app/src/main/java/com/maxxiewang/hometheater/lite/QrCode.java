package com.maxxiewang.hometheater.lite;
import android.graphics.Bitmap;
import android.graphics.Color;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
final class QrCode{
    static Bitmap bitmap(String value,int size)throws Exception{
        BitMatrix m=new QRCodeWriter().encode(value,BarcodeFormat.QR_CODE,size,size);int[] p=new int[m.getWidth()*m.getHeight()];
        for(int y=0;y<m.getHeight();y++)for(int x=0;x<m.getWidth();x++)p[y*m.getWidth()+x]=m.get(x,y)?Color.BLACK:Color.WHITE;
        return Bitmap.createBitmap(p,m.getWidth(),m.getHeight(),Bitmap.Config.ARGB_8888);
    }
}
