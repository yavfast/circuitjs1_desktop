package com.lushprojects.circuitjs1.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** [SP_EXP_02_08] Names of the circuit in expressions. */
class ExprParserTest {

    private static String references(String expression) {
        ExprParser parser = new ExprParser(expression);
        parser.parseExpression();
        assertNull(parser.gotError(), expression);
        return parser.getReferences().toString();
    }

    private static void fails(String expression) {
        ExprParser parser = new ExprParser(expression);
        parser.parseExpression();
        assertNotNull(parser.gotError(), expression);
    }

    @Test
    void namesKeepTheirCaseAndShareASlot() {
        assertEquals("[v(In), v(in), i(a)]", references("V(In) + v(in)-i( a )+DVDT(in)*didt(a)"));
        assertEquals("[v(my node), v(b,c)]", references("v( my node , \"b,c\")"));
    }

    @Test
    void inputsStayInputs() {
        assertEquals("[]", references("i+didt+(i)^2+a*dadt+max(b,i)"));
    }

    @Test
    void errors() {
        for (String s : new String[] { "v", "v()", "v(a", "v(\"a)", "i(a,b)", "dvdt", "v(a) b", "v(\"a\"b)" })
            fails(s);
    }

    @Test
    void values() {
        ExprParser parser = new ExprParser("v(x,y)*i(a) + dvdt(x)");
        Expr e = parser.parseExpression();
        ExprState s = new ExprState(0);
        s.setReferenceCount(3);
        s.timeStep = .5;
        s.refValues = new double[] { 5, 2, 10 };
        assertEquals(30 + 10, e.eval(s), 1e-12);
        s.updateLastValues(0);
        s.refValues[0] = 6;
        assertEquals(40 + 2, e.eval(s), 1e-12);
        s.reset();
        s.timeStep = .5;
        assertEquals(40 + 12, e.eval(s), 1e-12);
    }

    private static String spice(String expression) {
        ExprParser parser = new ExprParser(expression);
        Expr e = parser.parseExpression();
        assertNull(parser.gotError(), expression);
        return e.toSpice(new String[] { "V(p)", "V(q)" }, new String[] { "V(out)" });
    }

    /** [SP_IOF_02_09] */
    @Test
    void spiceNotation() {
        assertEquals("(V(p)+(2.0*V(q)))", spice("a+2*b"));
        assertEquals("(V(p)*V(p)*V(p))", spice("a^3"));
        assertEquals("pow(V(p),0.5)", spice("a^0.5"));
        assertEquals("(sgn(V(p))*pow(abs(V(p)),9.0))", spice("a^9"));
        assertEquals("pow(abs(V(p)),10.0)", spice("a^10"));
        assertEquals("ln(V(out))", spice("log(v(out))"));
        assertEquals("(V(p)>1.0 ? 1 : 0)", spice("a>1"));
        assertEquals("max(max(V(p),V(q)),1.0)", spice("max(a,b,1)"));
        assertEquals("0", spice("c"));
    }

    @Test
    void whatReadsThePastHasNoSpiceNotation() {
        assertNull(spice("1+dadt"));
        assertNull(spice("lastoutput+a"));
    }
}
