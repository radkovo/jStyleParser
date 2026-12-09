package cz.vutbr.web.csskit;

import java.util.ArrayList;
import java.util.List;

import cz.vutbr.web.css.CSSFactory;
import cz.vutbr.web.css.Term;
import cz.vutbr.web.css.TermColor;
import cz.vutbr.web.css.TermAngle;
import cz.vutbr.web.css.TermFunction;
import cz.vutbr.web.css.TermIdent;
import cz.vutbr.web.css.TermInteger;
import cz.vutbr.web.css.TermNumber;
import cz.vutbr.web.css.TermOperator;
import cz.vutbr.web.css.TermPercent;

/**
 * TermColor implementation that represents a color defined by a standard color
 * specification without usign special keywords.
 * TODO: Clipping should be done against devices gamut
 * @author Jan Svercl, VUT Brno, 2008
 * 			modified by Karel Piwko, 2008
 *          CSS3 extensions by Radek Burget, 2013
 */
public class TermColorImpl extends TermImpl<Color> implements TermColor {
    
	protected static final String COLOR_RGB_NAME = "rgb";
    protected static final String COLOR_RGBA_NAME = "rgba";
    protected static final String COLOR_HSL_NAME = "hsl";
    protected static final String COLOR_HSLA_NAME = "hsla";
	protected static final int COLOR_PARAMS_COUNT = 3;
	protected static final int MAX_VALUE = 255;
	protected static final int MIN_VALUE = 0;
	protected static final int PERCENT_CONVERSION = 100;
    protected static final int MAX_HUE = 360;
	
    protected TermColorImpl(int r, int g, int b) {
        value = new Color(r, g, b);
    }
    
    protected TermColorImpl(int r, int g, int b, int a) {
        value = new Color(r, g, b, a);
    }
    
    protected TermColorImpl(Color value) {
        this.value = value;
    }

    @Override
    public Keyword getKeyword() {
        return Keyword.none;
    }

    @Override
    public boolean isTransparent() {
        return (value.getAlpha() == 0);
    }

    @Override
    public String toString() {
    	
    	StringBuilder sb = new StringBuilder();
    	
    	if(operator!=null) sb.append(operator.value());
    	
    	if (value.getAlpha() == 255) { //use hash notation if aplha is not used
            String s = Integer.toHexString(value.getRGB() & 0xffffff );
            if ( s.length() < 6 ) { 
                s = "000000".substring(0, 6 - s.length()) + s;
            }
            sb.append(OutputUtil.HASH_SIGN).append(s);
    	} else { //use rgba() when aplha is used
    	    sb.append("rgba(");
    	    sb.append(value.getRed());
    	    sb.append(',');
            sb.append(value.getGreen());
            sb.append(',');
            sb.append(value.getBlue());
            sb.append(',');
            sb.append(Math.round(value.getAlpha() / 2.55) / 100.0);
            sb.append(")");
    	}
    
        return sb.toString();
    }
    
    /**
     * Checks indent value against color card.
     * If its value matches, new TermColor is returned which is 
     * subject of replace of TermIndent afterwards
     * @param ident Identifier possibly holding color's name
     * @return <code>TermColor</code> if color matches, <code>null</code> elsewhere
     */
    public static TermColor getColorByIdent(TermIdent ident) {
    	final TermColor c = ColorCard.getTermColor(ident.getValue());
    	// copy the color card value because it may be modified later (e.g. operators added)
    	if (c == null) {
    	    return null;
    	} else if (c instanceof TermColorKeywordImpl) {
    	    return new TermColorKeywordImpl(c.getKeyword(), c.getValue());
    	} else {
            return new TermColorImpl(c.getValue());
    	}
    }
    
    /**
     * Creates color from string in form #ABC or #AABBCC, or
     * just simply ABC and AABBCC.
     * where A, B, C are hexadecimal digits. 
     * @param hash Hash string
     * @return Created color or <code>null</code> in case of error
     */
    public static TermColor getColorByHash(String hash) {

    	if(hash==null)
    		throw new IllegalArgumentException("Invalid hash value (null) for color construction");
    	
    	// lowercase and remove hash character, if any
    	hash = hash.toLowerCase().replaceAll("^#", "");
    	
    	// color written in #RGB format
        if(hash.matches("^[0-9a-f]{3}$")) {
            String r = hash.substring(0, 1);
            String g = hash.substring(1, 2);
            String b = hash.substring(2, 3);
            return new TermColorImpl(Integer.parseInt(r+r, 16), Integer.parseInt(g+g, 16), Integer.parseInt(b+b, 16));
        }
        // color written in #RGBA format
        else if(hash.matches("^[0-9a-f]{4}$")) {
            String r = hash.substring(0, 1);
            String g = hash.substring(1, 2);
            String b = hash.substring(2, 3);
            String a = hash.substring(3, 4);
            return new TermColorImpl(Integer.parseInt(r+r, 16), Integer.parseInt(g+g, 16), Integer.parseInt(b+b, 16), Integer.parseInt(a+a, 16));
        }
        // color written in #RRGGBB format
        else if(hash.matches("^[0-9a-f]{6}$")) {
            String r = hash.substring(0, 2);
            String g = hash.substring(2, 4);
            String b = hash.substring(4, 6);
            return new TermColorImpl(Integer.parseInt(r, 16), Integer.parseInt(g, 16), Integer.parseInt(b, 16));
        }
        // color written in #RRGGBBAA format
        else if(hash.matches("^[0-9a-f]{8}$")) {
            String r = hash.substring(0, 2);
            String g = hash.substring(2, 4);
            String b = hash.substring(4, 6);
            String a = hash.substring(6, 8);
            return new TermColorImpl(Integer.parseInt(r, 16), Integer.parseInt(g, 16), Integer.parseInt(b, 16), Integer.parseInt(a, 16));
        }
        // invalid hash
        return null;
    }
    
    /**
     * Creates color from a color function: <code>rgb()</code>, <code>rgba()</code>, <code>hsl()</code>
     * and <code>hsla()</code> in the legacy (comma-separated) syntax, and additionally the CSS Color 4
     * space-separated syntax of <code>rgb()</code>, <code>hsl()</code>, <code>hwb()</code>, <code>lab()</code>,
     * <code>lch()</code>, <code>oklab()</code>, <code>oklch()</code> and <code>color()</code>
     * (e.g. <code>color(srgb 1 1 1 / 0.6)</code> as produced by browsers for computed values).
     * Colors outside the sRGB gamut are clipped.
     * @param func Function to be tested
     * @return Created color if parsing matched, <code>null</code> otherwise
     */
    public static TermColor getColorByFunction(TermFunction func) {
        TermColor ret = getColorByLegacyFunction(func);
        if (ret == null)
            ret = getColorByModernFunction(func);
        return ret;
    }
    
    /**
     * Creates color from the legacy comma-separated <code>rgb()</code>, <code>rgba()</code>,
     * <code>hsl()</code> or <code>hsla()</code> function.
     * @param func Function to be tested
     * @return Created color if parsing matched, <code>null</code> otherwise
     */
    private static TermColor getColorByLegacyFunction(TermFunction func) {
    	
        List<Term<?>> args = func.getSeparatedValues(CSSFactory.getTermFactory().createOperator(','), false);
        if (args != null)
        {
        	final String fname = func.getFunctionName().toLowerCase();
        	final boolean argCountOk = args.size() == COLOR_PARAMS_COUNT || args.size() == COLOR_PARAMS_COUNT + 1;
        	// CSS Color 4: rgb() and rgba() (hsl() and hsla()) are aliases accepting an optional alpha
        	if ((COLOR_RGB_NAME.equals(fname) || COLOR_RGBA_NAME.equals(fname)) && argCountOk) {
        		
                boolean percVals = false;
                boolean intVals = false;
        		int[] rgb = new int[COLOR_PARAMS_COUNT];
        		for(int i = 0; i < COLOR_PARAMS_COUNT; i++) {
        		    Term<?> term = args.get(i);
        			// term is number and numeric
        			if(term instanceof TermInteger ) {
        				rgb[i] = ((TermInteger)term).getIntValue();
        				intVals = true;
        			}
        			// term is percent
        			else if(term instanceof TermPercent) {
        				final int value = ((TermPercent) term).getValue().intValue();
        				rgb[i] = (value * MAX_VALUE) / PERCENT_CONVERSION;
        				percVals = true;
        			}
        			// not valid term
        			else {
        				return null;
        			}
        		}
        		
        		if (percVals && intVals) //do not allow both percentages and int values combined
        		    return null;
        		
        		// limits
        		for(int i = 0; i < rgb.length; i++) {
        			if(rgb[i] < MIN_VALUE) rgb[i] = MIN_VALUE;
        			if(rgb[i] > MAX_VALUE) rgb[i] = MAX_VALUE;
        		}
        		
        		//alpha
        		int a = MAX_VALUE;
        		if (args.size() > COLOR_PARAMS_COUNT)
        		{
        		    Term<?> term = args.get(COLOR_PARAMS_COUNT);
        		    if (term instanceof TermNumber || term instanceof TermInteger) {
        		        float alpha = getFloatValue(term);
        		        a = Math.round(alpha * MAX_VALUE);
        		        if (a < MIN_VALUE) a = MIN_VALUE;
        		        if (a > MAX_VALUE) a = MAX_VALUE;
        		    }
        		    else
        		        return null; //unacceptable alpha value
        		}
        		
        		return new TermColorImpl(rgb[0], rgb[1], rgb[2], a);
        	}
        	else if ((COLOR_HSL_NAME.equals(fname) || COLOR_HSLA_NAME.equals(fname)) && argCountOk) {
    
        	    float h, s, l;
        	    Term<?> hterm = args.get(0);
                if (hterm instanceof TermNumber || hterm instanceof TermInteger) {
                    h = getFloatValue(hterm);
        	        while (h >= MAX_HUE) h -= MAX_HUE;
        	        while (h < 0) h += MAX_HUE;
        	        h = h / MAX_HUE; //normalize to 0..1
        	    }
        	    else
        	        return null;
    
                Term<?> sterm = args.get(1);
                if (sterm instanceof TermPercent) {
                    int is = ((TermPercent) sterm).getValue().intValue();
                    if (is > 100) is = 100;
                    else if (is < 0) is = 0;
                    s = is / 100.0f;
                }
                else
                    return null;
        	    
                Term<?> lterm = args.get(2);
                if (lterm instanceof TermPercent) {
                    int il = ((TermPercent) lterm).getValue().intValue();
                    if (il > 100) il = 100;
                    else if (il < 0) il = 0;
                    l = il / 100.0f;
                }
                else
                    return null;
                
                int[] rgb = hslToRgb(h, s, l);
                
                // alpha
                int a = MAX_VALUE;
                if (args.size() > COLOR_PARAMS_COUNT)
                {
                    Term<?> term = args.get(3);
                    if (term instanceof TermNumber || term instanceof TermInteger) {
                        float alpha = getFloatValue(term);
                        a = Math.round(alpha * MAX_VALUE);
                        if (a < MIN_VALUE) a = MIN_VALUE;
                        if (a > MAX_VALUE) a = MAX_VALUE;
                    }
                    else
                        return null; // unacceptable alpha value
                }
    
                return new TermColorImpl(rgb[0], rgb[1], rgb[2], a);
            }
        	// invalid function
        	else
        	    return null;
        }
        else
            return null; //couldn't parse arguments
    }
	
    private static float getFloatValue(Term<?> term)
    {
        if (term instanceof TermNumber)
            return ((TermNumber) term).getValue().floatValue();
        else if (term instanceof TermInteger)
            return ((TermInteger) term).getValue().floatValue();
        else
            return 0;
    }
    
    /**
     * Converts the HSL color model to RGB
     * @param h hue normalized to 0..1
     * @param s saturation normalized to 0..1
     * @param l level normalized to 0..1
     * @return an array of three values R, G and B in the interval 0..255
     */
    private static int[] hslToRgb(float h, float s, float l) {
        
        int[] ret = new int[3];
        
        float m2 = (l <= 0.5f) ? l * (s + 1) : l + s - l * s; 
        float m1 = l * 2 - m2;
        ret[0] = Math.round(hueToRgb(m1, m2, h + 1.0f/3.0f) * MAX_VALUE);
        ret[1] = Math.round(hueToRgb(m1, m2, h) * MAX_VALUE);
        ret[2] = Math.round(hueToRgb(m1, m2, h - 1.0f/3.0f) * MAX_VALUE);
        return ret;
    }
    
    private static float hueToRgb(float m1, float m2, float h) {
        if (h < 0) h += 1;
        if (h > 1) h -= 1;
        if (h * 6 < 1) return m1 + (m2 - m1) * h * 6;
        if (h * 2 < 1) return m2;
        if (h * 3 < 2) return m1 + (m2 -m1 ) * (2.0f/3.0f - h) * 6;
        return m1;
    }

    //======================================================================================
    // CSS Color 4 syntax
    
    /**
     * Creates color from a CSS Color 4 function with space-separated components and an optional
     * alpha value separated by a slash, e.g. <code>rgb(0 0 0 / 50%)</code>, <code>oklch(0.6 0.1 200)</code>
     * or <code>color(srgb 1 1 1 / 0.6)</code>. The <code>none</code> keyword is treated as zero.
     * @param func Function to be tested
     * @return Created color if parsing matched, <code>null</code> otherwise
     */
    private static TermColor getColorByModernFunction(TermFunction func) {
        final String name = func.getFunctionName().toLowerCase();
        final boolean isColorFunc = "color".equals(name);
        String space = null; // color space for color()
        final List<Term<?>> comps = new ArrayList<>(3);
        Term<?> alpha = null;
        boolean slash = false;
        for (Term<?> t : func) {
            if (t instanceof TermOperator) {
                if (((TermOperator) t).getValue() == '/' && !slash && comps.size() == 3)
                    slash = true;
                else
                    return null;
            } else if (slash) {
                if (alpha != null) return null;
                alpha = t;
            } else if (isColorFunc && space == null) {
                if (t instanceof TermIdent)
                    space = ((TermIdent) t).getValue().toLowerCase();
                else
                    return null;
            } else {
                comps.add(t);
            }
        }
        if (comps.size() != 3 || (slash && alpha == null))
            return null;
        
        double a = 1.0;
        if (alpha != null) {
            final Double av = getComponent(alpha, 1.0);
            if (av == null) return null;
            a = av;
        }
        
        final double[] rgb; // gamma-encoded sRGB, 0..1
        switch (name) {
            case "rgb":
            case "rgba":
                rgb = getComponents(comps, 255.0, 255.0, 255.0);
                if (rgb != null)
                    for (int i = 0; i < 3; i++) rgb[i] /= 255.0;
                break;
            case "hsl":
            case "hsla":
                rgb = modernHslToRgb(comps);
                break;
            case "hwb":
                rgb = hwbToRgb(comps);
                break;
            case "lab":
                rgb = labToRgb(getComponents(comps, 100.0, 125.0, 125.0));
                break;
            case "lch":
                rgb = labToRgb(lchToLab(getPolarComponents(comps, 100.0, 150.0)));
                break;
            case "oklab":
                rgb = oklabToRgb(getComponents(comps, 1.0, 0.4, 0.4));
                break;
            case "oklch":
                rgb = oklabToRgb(lchToLab(getPolarComponents(comps, 1.0, 0.4)));
                break;
            case "color":
                rgb = colorSpaceToRgb(space, getComponents(comps, 1.0, 1.0, 1.0));
                break;
            default:
                return null;
        }
        if (rgb == null)
            return null;
        return new TermColorImpl(toByte(rgb[0]), toByte(rgb[1]), toByte(rgb[2]), toByte(a));
    }
    
    /**
     * Gets the numeric value of a color component.
     * @param t the term
     * @param percentRef the value corresponding to 100%
     * @return the value or {@code null} when the term is not a number, percentage or {@code none}
     */
    private static Double getComponent(Term<?> t, double percentRef) {
        if (t instanceof TermPercent)
            return ((TermPercent) t).getValue() / 100.0 * percentRef;
        else if (t instanceof TermInteger || t instanceof TermNumber)
            return (double) getFloatValue(t);
        else if (t instanceof TermIdent && "none".equalsIgnoreCase(((TermIdent) t).getValue()))
            return 0.0;
        else
            return null;
    }
    
    /**
     * Gets a hue value in degrees (a number, an angle or {@code none}).
     */
    private static Double getHue(Term<?> t) {
        if (t instanceof TermAngle) {
            final TermAngle at = (TermAngle) t;
            final double v = at.getValue();
            if (at.getUnit() == null) return v;
            switch (at.getUnit()) {
                case rad: return Math.toDegrees(v);
                case grad: return v * 0.9;
                case turn: return v * 360.0;
                default: return v;
            }
        }
        else if (t instanceof TermInteger || t instanceof TermNumber)
            return (double) getFloatValue(t);
        else if (t instanceof TermIdent && "none".equalsIgnoreCase(((TermIdent) t).getValue()))
            return 0.0;
        else
            return null;
    }
    
    private static double[] getComponents(List<Term<?>> comps, double ref0, double ref1, double ref2) {
        final double[] refs = {ref0, ref1, ref2};
        final double[] ret = new double[3];
        for (int i = 0; i < 3; i++) {
            final Double v = getComponent(comps.get(i), refs[i]);
            if (v == null) return null;
            ret[i] = v;
        }
        return ret;
    }
    
    /** Lightness, chroma and hue (in degrees) of lch() or oklch(). */
    private static double[] getPolarComponents(List<Term<?>> comps, double lRef, double cRef) {
        final Double l = getComponent(comps.get(0), lRef);
        final Double c = getComponent(comps.get(1), cRef);
        final Double h = getHue(comps.get(2));
        if (l == null || c == null || h == null) return null;
        return new double[] {l, Math.max(0.0, c), h};
    }
    
    private static double[] lchToLab(double[] lch) {
        if (lch == null) return null;
        final double h = Math.toRadians(lch[2]);
        return new double[] {lch[0], lch[1] * Math.cos(h), lch[1] * Math.sin(h)};
    }
    
    private static float normalizeHue(double hdeg) {
        double h = hdeg % 360.0;
        if (h < 0) h += 360.0;
        return (float) (h / 360.0);
    }
    
    private static double[] modernHslToRgb(List<Term<?>> comps) {
        final Double h = getHue(comps.get(0));
        final Double s = getComponent(comps.get(1), 100.0); // numbers mean percentages here
        final Double l = getComponent(comps.get(2), 100.0);
        if (h == null || s == null || l == null) return null;
        final int[] rgb = hslToRgb(normalizeHue(h), (float) clip(s / 100.0), (float) clip(l / 100.0));
        return new double[] {rgb[0] / 255.0, rgb[1] / 255.0, rgb[2] / 255.0};
    }
    
    private static double[] hwbToRgb(List<Term<?>> comps) {
        final Double h = getHue(comps.get(0));
        final Double w = getComponent(comps.get(1), 100.0);
        final Double b = getComponent(comps.get(2), 100.0);
        if (h == null || w == null || b == null) return null;
        double wn = clip(w / 100.0);
        double bn = clip(b / 100.0);
        if (wn + bn >= 1.0) {
            final double gray = wn / (wn + bn);
            return new double[] {gray, gray, gray};
        }
        final int[] pure = hslToRgb(normalizeHue(h), 1.0f, 0.5f);
        final double[] ret = new double[3];
        for (int i = 0; i < 3; i++)
            ret[i] = pure[i] / 255.0 * (1.0 - wn - bn) + wn;
        return ret;
    }
    
    // conversion matrices from the CSS Color 4 specification (sample code)
    private static final double[][] XYZ_D65_TO_LIN_SRGB = {
            { 3.2409699419045226, -1.537383177570094, -0.4986107602930034 },
            { -0.9692436362808796, 1.8759675015077202, 0.04155505740717559 },
            { 0.05563007969699366, -0.20397695888897652, 1.0569715142428786 } };
    private static final double[][] D50_TO_D65 = {
            { 0.955473421488075, -0.02309845494876471, 0.06325924320057072 },
            { -0.0283697093338637, 1.0099953980813041, 0.021041441191917323 },
            { 0.012314014864481998, -0.020507649298898964, 1.330365926242124 } };
    private static final double[][] LIN_P3_TO_XYZ_D65 = {
            { 0.4865709486482162, 0.26566769316909306, 0.1982172852343625 },
            { 0.2289745640697488, 0.6917385218365064, 0.079286914093745 },
            { 0.0, 0.04511338185890264, 1.043944368900976 } };
    private static final double[] D50_WHITE = { 0.3457 / 0.3585, 1.0, (1.0 - 0.3457 - 0.3585) / 0.3585 };
    
    private static double[] mul(double[][] m, double[] v) {
        final double[] ret = new double[3];
        for (int i = 0; i < 3; i++)
            ret[i] = m[i][0] * v[0] + m[i][1] * v[1] + m[i][2] * v[2];
        return ret;
    }
    
    private static double[] labToRgb(double[] lab) {
        if (lab == null) return null;
        final double kappa = 24389.0 / 27.0;
        final double eps = 216.0 / 24389.0;
        final double l = lab[0];
        final double f1 = (l + 16.0) / 116.0;
        final double f0 = lab[1] / 500.0 + f1;
        final double f2 = f1 - lab[2] / 200.0;
        final double x = (f0 * f0 * f0 > eps) ? f0 * f0 * f0 : (116.0 * f0 - 16.0) / kappa;
        final double y = (l > kappa * eps) ? f1 * f1 * f1 : l / kappa;
        final double z = (f2 * f2 * f2 > eps) ? f2 * f2 * f2 : (116.0 * f2 - 16.0) / kappa;
        final double[] xyz50 = { x * D50_WHITE[0], y * D50_WHITE[1], z * D50_WHITE[2] };
        return xyzD65ToRgb(mul(D50_TO_D65, xyz50));
    }
    
    private static double[] oklabToRgb(double[] lab) {
        if (lab == null) return null;
        final double l = lab[0] + 0.3963377774 * lab[1] + 0.2158037573 * lab[2];
        final double m = lab[0] - 0.1055613458 * lab[1] - 0.0638541728 * lab[2];
        final double s = lab[0] - 0.0894841775 * lab[1] - 1.2914855480 * lab[2];
        final double l3 = l * l * l, m3 = m * m * m, s3 = s * s * s;
        final double[] lin = {
                4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3,
                -1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3,
                -0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3 };
        return linToSrgb(lin);
    }
    
    private static double[] colorSpaceToRgb(String space, double[] c) {
        if (space == null || c == null) return null;
        switch (space) {
            case "srgb":
                return c;
            case "srgb-linear":
                return linToSrgb(c);
            case "display-p3":
                return xyzD65ToRgb(mul(LIN_P3_TO_XYZ_D65, srgbToLin(c)));
            case "xyz":
            case "xyz-d65":
                return xyzD65ToRgb(c);
            case "xyz-d50":
                return xyzD65ToRgb(mul(D50_TO_D65, c));
            default:
                return null; // unsupported color space (a98-rgb, prophoto-rgb, rec2020, custom)
        }
    }
    
    private static double[] xyzD65ToRgb(double[] xyz) {
        return linToSrgb(mul(XYZ_D65_TO_LIN_SRGB, xyz));
    }
    
    private static double[] linToSrgb(double[] lin) {
        final double[] ret = new double[3];
        for (int i = 0; i < 3; i++) {
            final double v = Math.abs(lin[i]);
            final double g = (v <= 0.0031308) ? 12.92 * v : 1.055 * Math.pow(v, 1.0 / 2.4) - 0.055;
            ret[i] = Math.copySign(g, lin[i]);
        }
        return ret;
    }
    
    private static double[] srgbToLin(double[] rgb) {
        final double[] ret = new double[3];
        for (int i = 0; i < 3; i++) {
            final double v = Math.abs(rgb[i]);
            final double l = (v <= 0.04045) ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
            ret[i] = Math.copySign(l, rgb[i]);
        }
        return ret;
    }
    
    private static double clip(double v) {
        return (v < 0.0) ? 0.0 : (v > 1.0 ? 1.0 : v);
    }
    
    private static int toByte(double v) {
        if (Double.isNaN(v)) return 0;
        return (int) Math.round(clip(v) * MAX_VALUE);
    }
    
}
