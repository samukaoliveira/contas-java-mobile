package br.com.contas.mobile.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import org.json.JSONArray;

public final class BalanceChart extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final double[] values;
    private final double min,max;
    private final String first,last;

    public BalanceChart(Context context) { this(context,new JSONArray()); }
    public BalanceChart(Context context,JSONArray points) {
        super(context);
        values=new double[points.length()];
        double low=0,high=0;
        for(int i=0;i<values.length;i++) {
            values[i]=points.optJSONObject(i).optDouble("balance",0);
            low=Math.min(low,values[i]); high=Math.max(high,values[i]);
        }
        min=low; max=high==low?low+1:high;
        first=values.length==0?"":points.optJSONObject(0).optString("period");
        last=values.length==0?"":points.optJSONObject(values.length-1).optString("period");
        setContentDescription("Gráfico de evolução do saldo. Os valores aparecem na lista abaixo.");
    }
    private float dp(float value) { return value*getResources().getDisplayMetrics().density; }
    private float y(double value,float top,float bottom) {
        return (float)(bottom-(value-min)/(max-min)*(bottom-top));
    }
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if(values.length==0) return;
        float left=dp(12),right=getWidth()-dp(12),top=dp(12),bottom=getHeight()-dp(28);
        paint.setColor(Ui.LINE); paint.setStrokeWidth(dp(1));
        c.drawLine(left,y(0,top,bottom),right,y(0,top,bottom),paint);
        path.reset();
        for(int i=0;i<values.length;i++) {
            float x=values.length==1?(left+right)/2:left+(right-left)*i/(values.length-1);
            float py=y(values[i],top,bottom);
            if(i==0) path.moveTo(x,py); else path.lineTo(x,py);
        }
        paint.setColor(Ui.TEAL); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(2));
        c.drawPath(path,paint); paint.setStyle(Paint.Style.FILL);
        for(int i=0;i<values.length;i++) {
            float x=values.length==1?(left+right)/2:left+(right-left)*i/(values.length-1);
            c.drawCircle(x,y(values[i],top,bottom),dp(3),paint);
        }
        paint.setColor(Ui.MUTED); paint.setTextSize(dp(11));
        c.drawText(first,left,getHeight()-dp(7),paint);
        if(values.length>1) c.drawText(last,right-paint.measureText(last),getHeight()-dp(7),paint);
    }
}
