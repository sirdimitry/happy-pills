package local.doseclock.med;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;
import local.doseclock.med.next.R;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Cabinet-only descriptive metadata. No medication recognition, medical advice, dose
 * calculation or persistence happens here. The Main editor commits State on Save.
 */
public final class MedicineAppearance {
    private MedicineAppearance() {}
    public static final String COLOR_FIELD = "pill_color", CATEGORY_FIELD = "med_category", FORM_FIELD = "med_form";
    public static final String UNKNOWN = "unknown", MULTICOLOR = "multicolor";

    // FDA SPL's usual 12 color names + ordinary cream/beige, multicolor and unknown.
    // These are illustrative, display-only swatches, not color standards for a medicine.
    private static final String[] COLORS = {
        "white","gray","black","red","purple","pink","green","yellow","orange","brown",
        "blue","turquoise","beige","cream","raspberry","clear",MULTICOLOR,UNKNOWN
    };
    private static final int[] COLOR_LABELS = {
        R.string.med_appearance_color_white,R.string.med_appearance_color_gray,R.string.med_appearance_color_black,
        R.string.med_appearance_color_red,R.string.med_appearance_color_purple,R.string.med_appearance_color_pink,
        R.string.med_appearance_color_green,R.string.med_appearance_color_yellow,R.string.med_appearance_color_orange,
        R.string.med_appearance_color_brown,R.string.med_appearance_color_blue,R.string.med_appearance_color_turquoise,
        R.string.med_appearance_color_beige,R.string.med_appearance_color_cream,R.string.med_color_raspberry,R.string.med_color_clear,R.string.med_appearance_color_multicolor,
        R.string.med_appearance_unknown
    };
    private static final int[] COLOR_VALUES = {
        0xfffafafa,0xff9297a1,0xff27262a,0xffd95356,0xff9a73c8,0xffec94ac,0xff64ab83,0xfff0cc57,
        0xffeb9458,0xff9b7156,0xff658cda,0xff55b8ba,0xffd8bca0,0xfff7e7b6,0xffc42c76,0,0,0
    };

    private static final String[] CATEGORIES = {
        UNKNOWN,"antihistamine","allergy","antibiotic","antiviral","antifungal","pain_fever","digestive",
        "cardiovascular","respiratory","vitamins_supplements","supplement","skin","hormones","other"
    };
    private static final int[] CATEGORY_LABELS = {
        R.string.med_appearance_unknown,R.string.med_appearance_category_antihistamine,
        R.string.med_appearance_category_allergy,R.string.med_appearance_category_antibiotic,
        R.string.med_appearance_category_antiviral,R.string.med_appearance_category_antifungal,
        R.string.med_appearance_category_pain_fever,R.string.med_appearance_category_digestive,
        R.string.med_appearance_category_cardiovascular,R.string.med_appearance_category_respiratory,
        R.string.med_appearance_category_vitamins_supplements,R.string.med_appearance_category_supplement,R.string.med_appearance_category_skin,
        R.string.med_appearance_category_hormones,R.string.med_appearance_other
    };

    private static final String[] FORMS = {
        UNKNOWN,"tablet","capsule","syrup","suspension","drops","injection","powder","sachet","liquid","other"
    };
    private static final int[] FORM_LABELS = {
        R.string.med_appearance_unknown,R.string.med_appearance_form_tablet,R.string.med_appearance_form_capsule,
        R.string.med_appearance_form_syrup,R.string.med_appearance_form_suspension,R.string.med_appearance_form_drops,
        R.string.med_appearance_form_injection,R.string.med_appearance_form_powder,R.string.med_appearance_form_sachet,R.string.med_form_liquid,R.string.med_appearance_other
    };

    private static int index(String value, String[] choices) {
        if (value != null) {
            for (int i=0;i<choices.length;i++) if (choices[i].equals(value)) return i;
        }
        for (int i=0;i<choices.length;i++) if (UNKNOWN.equals(choices[i])) return i;
        throw new IllegalStateException("Missing unknown option");
    }
    public static String normalizeColor(String code) { return COLORS[index(code,COLORS)]; }
    public static String normalizeCategory(String code) { return CATEGORIES[index(code,CATEGORIES)]; }
    public static String normalizeForm(String code) { return FORMS[index(code,FORMS)]; }
    public static String color(JSONObject stock) { return normalizeColor(stock==null?null:stock.optString(COLOR_FIELD,null)); }
    public static String bottleColor(JSONObject stock) {return normalizeColor(stock==null?null:stock.optString("bottle_color",null));}
    public static boolean liquidForm(String form){return "syrup".equals(form)||"suspension".equals(form)||"drops".equals(form)||"injection".equals(form)||"liquid".equals(form);}
    public static boolean specialForm(String form){return liquidForm(form)||"powder".equals(form)||"sachet".equals(form);}
    public static String category(JSONObject stock) { return normalizeCategory(stock==null?null:stock.optString(CATEGORY_FIELD,null)); }
    public static String form(JSONObject stock) { return normalizeForm(stock==null?null:stock.optString(FORM_FIELD,null)); }
    public static boolean hasSingleColor(String code) { return COLOR_VALUES[index(code,COLORS)]!=0; }
    public static boolean isMulticolor(String code) { return MULTICOLOR.equals(normalizeColor(code)); }
    public static int colorArgb(String code,int fallback) {
        int value=COLOR_VALUES[index(code,COLORS)]; return value==0?fallback:value;
    }
    public static String colorLabel(Context c,String code) { return c.getString(COLOR_LABELS[index(code,COLORS)]); }
    public static String categoryLabel(Context c,String code) { return c.getString(CATEGORY_LABELS[index(code,CATEGORIES)]); }
    public static String formLabel(Context c,String code) { return c.getString(FORM_LABELS[index(code,FORMS)]); }
    public static String[] colorCodes() { return COLORS.clone(); }
    public static String[] categoryCodes() { return CATEGORIES.clone(); }
    public static String[] formCodes() { return FORMS.clone(); }

    /**
     * In-memory edit buffer. Construct it from a cabinet record, or null for a new medicine.
     * Changing controls never changes a JSONObject until Main explicitly calls writeTo().
     */
    public static final class State {
        public String color,category,form,bottle;
        public Runnable onColorChange,onFormChange,onBottleChange,onCategoryRefresh;
        public boolean categoryManual,categorySuggested;
        public void suggestCategory(String value){if(!categoryManual&&UNKNOWN.equals(category)&&!UNKNOWN.equals(normalizeCategory(value))){category=normalizeCategory(value);categorySuggested=true;if(onCategoryRefresh!=null)onCategoryRefresh.run();}}
        private final String initialColor,initialCategory,initialForm,initialBottle;
        public State(JSONObject stock) {
            color=initialColor=MedicineAppearance.color(stock);
            category=initialCategory=MedicineAppearance.category(stock);
            form=initialForm=MedicineAppearance.form(stock);
            bottle=initialBottle=MedicineAppearance.bottleColor(stock);
        }
        public State(String color,String category,String form) {
            this.color=initialColor=normalizeColor(color);
            this.category=initialCategory=normalizeCategory(category);
            this.form=initialForm=normalizeForm(form);
            bottle=initialBottle=UNKNOWN;
        }
        public boolean colorChanged(){return !initialColor.equals(normalizeColor(color));}
        public boolean categoryChanged(){return !initialCategory.equals(normalizeCategory(category));}
        public boolean formChanged(){return !initialForm.equals(normalizeForm(form));}
        public boolean changed(){return colorChanged()||categoryChanged()||formChanged()||!initialBottle.equals(normalizeColor(bottle));}
        public void writeTo(JSONObject stock)throws JSONException {
            stock.put(COLOR_FIELD,normalizeColor(color));
            stock.put(CATEGORY_FIELD,normalizeCategory(category));
            stock.put(FORM_FIELD,normalizeForm(form));stock.put("bottle_color",normalizeColor(bottle));
        }
        // Useful for editing grouped medicine batches: untouched fields do not erase another record's metadata.
        public void writeChangedTo(JSONObject stock)throws JSONException {
            if(colorChanged())stock.put(COLOR_FIELD,normalizeColor(color));
            if(categoryChanged())stock.put(CATEGORY_FIELD,normalizeCategory(category));
            if(formChanged())stock.put(FORM_FIELD,normalizeForm(form));
            if(!initialBottle.equals(normalizeColor(bottle)))stock.put("bottle_color",normalizeColor(bottle));
        }
    }

    /** Add the metadata section, without storing preferences or changing an existing stock. */
    public static void addTo(Main host,LinearLayout target,State state) {
        host.add(target,create(host,state),10);
    }

    public static View create(Main host,State state) {
        LinearLayout out=host.col();
        host.add(out,host.t(host.label(R.string.med_appearance_category),13,host.SUB,true),4);
        host.add(out,categoryPicker(host,state),6);
        host.add(out,host.t(host.label(R.string.med_appearance_group_hint),12,host.SUB,false),10);
        host.add(out,host.t(host.label(R.string.med_appearance_form),13,host.SUB,true),4);
        host.add(out,formPicker(host,state),10);
        host.add(out,colorPicker(host,state),4);
        host.add(out,host.t(host.label(R.string.med_appearance_visual_hint),12,host.SUB,false),0);
        return out;
    }

    public static View categoryPicker(Main host,State state) {
        return choice(host,state,true);
    }
    public static View formPicker(Main host,State state) {
        return choice(host,state,false);
    }

    private static View choice(Main host,State state,boolean group) {
        String[] codes=group?CATEGORIES:FORMS;
        int[] ids=group?CATEGORY_LABELS:FORM_LABELS;
        int title=group?R.string.med_appearance_category:R.string.med_appearance_form;
        LinearLayout line=host.row();
        line.setMinimumHeight(host.dp(52));
        line.setPadding(host.dp(12),host.dp(8),host.dp(8),host.dp(8));
        line.setBackground(new RippleDrawable(ColorStateList.valueOf(host.RIPPLE),
                host.framed(host.SOFT,host.EDGE,Main.ROW_RADIUS),host.box(Color.WHITE,Main.ROW_RADIUS)));
        TextView value=host.t("",15,host.FG,true);
        line.addView(value,new LinearLayout.LayoutParams(0,-2,1));
        line.addView(host.pillChevron(false),new LinearLayout.LayoutParams(host.dp(28),host.dp(28)));
        line.setFocusable(true);
        // Keep only one accessible click target for label + chevron.
        value.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        line.getChildAt(1).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Runnable refresh=()->{
            int current=index(group?state.category:state.form,codes);
            value.setText(host.label(ids[current]));
            line.setContentDescription(host.label(title)+": "+value.getText());
        };
        refresh.run();
        if(group)state.onCategoryRefresh=refresh;
        line.setOnClickListener(v->{
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            CharSequence[] labels=new CharSequence[ids.length];
            for(int i=0;i<ids.length;i++)labels[i]=host.label(ids[i]);
            host.pillDialog().setTitle(host.label(title))
                .setSingleChoiceItems(labels,index(group?state.category:state.form,codes),(dialog,which)->{
                    if(group){state.category=codes[which];state.categoryManual=true;state.categorySuggested=false;}else{state.form=codes[which];if(state.onFormChange!=null)state.onFormChange.run();}
                    refresh.run();dialog.dismiss();
                    line.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED);
                }).setNegativeButton(host.label(R.string.hp_cancel_13),null).show();
        });
        host.rowMotion(line);return line;
    }

    /** Compact responsive swatch grid. A readable label identifies the current choice. */
    public static View colorPicker(Main host,State state) {
        LinearLayout section=host.col();
        TextView selected=host.t("",13,host.SUB,true);
        selected.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        host.add(section,selected,4);
        Palette palette=new Palette(host,state,()->selected.setText(host.getString(
                R.string.med_appearance_selected_color,colorLabel(host,state.color))));
        selected.setText(host.getString(R.string.med_appearance_selected_color,colorLabel(host,state.color)));
        host.add(section,palette,0);
        return section;
    }

    private static final class Palette extends ViewGroup {
        private final Main host;
        private final State state;
        private final Runnable refresh;
        private int columns;
        Palette(Main host,State state,Runnable refresh) {
            super(host); this.host=host;this.state=state;this.refresh=refresh;
            setPadding(0,0,0,0);
            for(int i=0;i<COLORS.length;i++){
                final int option=i;
                Swatch chip=new Swatch(host,COLORS[i],host.label(COLOR_LABELS[i]));
                chip.setOnClickListener(v->{
                    MotionFeedback.tick(v);
                    state.color=COLORS[option];updateSelection();refresh.run();if(state.onColorChange!=null)state.onColorChange.run();MotionFeedback.pulse(v);
                    v.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED);
                });
                MotionFeedback.bind(chip,MotionFeedback.ICON);addView(chip,new LayoutParams(-2,-2));
            }
            updateSelection();
        }
        private void updateSelection(){
            int marked=index(state.color,COLORS);
            for(int i=0;i<getChildCount();i++){
                View v=getChildAt(i);v.setSelected(i==marked);v.invalidate();
            }
        }
        @Override protected void onMeasure(int ws,int hs){
            int width=MeasureSpec.getMode(ws)==MeasureSpec.UNSPECIFIED?host.dp(280):MeasureSpec.getSize(ws);
            int available=Math.max(1,width-getPaddingLeft()-getPaddingRight());
            // Use an actual measured width rather than window assumptions; wide landscape
            // grids gain columns while small displays keep large touch targets.
            columns=Math.max(1,Math.min(7,available/Math.max(1,host.dp(55))));
            int cellHeight=host.dp(54);
            for(int i=0;i<getChildCount();i++){
                int column=i%columns;
                int left=column*available/columns, right=(column+1)*available/columns;
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(right-left,MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(cellHeight,MeasureSpec.EXACTLY));
            }
            int rows=(getChildCount()+columns-1)/columns;
            setMeasuredDimension(resolveSize(width,ws),resolveSize(rows*cellHeight+getPaddingTop()+getPaddingBottom(),hs));
        }
        @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
            int available=Math.max(1,getWidth()-getPaddingLeft()-getPaddingRight()), cellHeight=host.dp(54);
            boolean rtl=getLayoutDirection()==View.LAYOUT_DIRECTION_RTL;
            for(int i=0;i<getChildCount();i++){
                int col=i%columns,row=i/columns;
                if(rtl)col=columns-1-col;
                int x=getPaddingLeft()+col*available/columns;
                int end=getPaddingLeft()+(col+1)*available/columns;
                int y=getPaddingTop()+row*cellHeight;
                getChildAt(i).layout(x,y,end,y+cellHeight);
            }
        }
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){
            super.onInitializeAccessibilityNodeInfo(info);
            info.setCollectionInfo(AccessibilityNodeInfo.CollectionInfo.obtain(
                    (getChildCount()+Math.max(1,columns)-1)/Math.max(1,columns),Math.max(1,columns),false,
                    AccessibilityNodeInfo.CollectionInfo.SELECTION_MODE_SINGLE));
        }
    }

    private static final class Swatch extends View {
        private final Main host;
        private final String code;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mark=new Path();
        Swatch(Main host,String code,String label){
            super(host);this.host=host;this.code=code;
            setFocusable(true);setContentDescription(label);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            setBackground(new RippleDrawable(ColorStateList.valueOf(host.RIPPLE),null,host.box(Color.WHITE,15)));
        }
        @Override public CharSequence getAccessibilityClassName(){return "android.widget.RadioButton";}
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){
            super.onInitializeAccessibilityNodeInfo(info);
            info.setCheckable(true);info.setChecked(isSelected());
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()/2f,cy=getHeight()/2f;
            float radius=Math.min(host.dp(18),Math.min(getWidth(),getHeight())*.34f);
            float ring=radius+host.dp(4);
            p.setStyle(Paint.Style.FILL);
            if(isMulticolor(code)){
                RectF r=new RectF(cx-radius,cy-radius,cx+radius,cy+radius);
                p.setColor(0xffec94ac);canvas.drawArc(r,-90,120,true,p);
                p.setColor(0xff658cda);canvas.drawArc(r,30,120,true,p);
                p.setColor(0xfff0cc57);canvas.drawArc(r,150,120,true,p);
            }else if("clear".equals(code)){
                p.setColor(host.SOFT);canvas.drawCircle(cx,cy,radius,p);p.setColor(0xff9fcee1);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(host.dp(2));canvas.drawArc(new RectF(cx-radius*.72f,cy-radius*.72f,cx+radius*.72f,cy+radius*.72f),205,100,false,p);p.setStyle(Paint.Style.FILL);
            }else if(hasSingleColor(code)){
                p.setColor(colorArgb(code,host.SOFT));canvas.drawCircle(cx,cy,radius,p);
            }else{
                p.setColor(host.SOFT);canvas.drawCircle(cx,cy,radius,p);
                p.setColor(host.SUB);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(host.dp(19));
                canvas.drawText("?",cx,cy-(p.ascent()+p.descent())/2,p);
            }
            // Delimit white/cream and near-black swatches against either background.
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(host.dp(1));p.setColor(host.SUB);
            canvas.drawCircle(cx,cy,radius,p);
            if(isSelected()||isFocused()){
                p.setColor(host.MINT);p.setStrokeWidth(host.dp(2.5f));canvas.drawCircle(cx,cy,ring,p);
            }
            // A second non-color indicator: check-mark in a small contrasting disk.
            if(isSelected()){
                float x=cx+radius*.67f,y=cy+radius*.68f,r=host.dp(8);
                p.setStyle(Paint.Style.FILL);p.setColor(host.MINT);canvas.drawCircle(x,y,r,p);
                p.setColor(host.ONACCENT);p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(host.dp(1.7f));p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
                mark.reset();mark.moveTo(x-host.dp(3.2f),y);mark.lineTo(x-host.dp(.8f),y+host.dp(2.3f));
                mark.lineTo(x+host.dp(3.5f),y-host.dp(2.6f));canvas.drawPath(mark,p);
                p.setStrokeCap(Paint.Cap.BUTT);p.setStrokeJoin(Paint.Join.MITER);
            }
            p.setStyle(Paint.Style.FILL);
        }
    }
}
