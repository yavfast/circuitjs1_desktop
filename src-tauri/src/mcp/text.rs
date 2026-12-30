//! The JSON text of a tool result, written as a script writes it (`JSON.stringify`): the page's
//! own server gave an agent that text, and a number must not read differently because another
//! program wrote it — `0.000001`, not `1e-6`.

use std::io;

use serde::Serialize;
use serde_json::ser::Formatter;
use serde_json::Value;

/// A number as ECMAScript's Number-to-string gives it: the shortest digits that read back the
/// same, laid out plainly for exponents from −7 to 20 and with an exponent beyond.
pub fn js_number(value: f64) -> String {
    if value == 0.0 || !value.is_finite() {
        // JSON has no other zero, and holds no number that is not finite
        return "0".to_string();
    }
    let shortest = format!("{value:e}");
    let (mantissa, exponent) = shortest.split_once('e').unwrap_or((&shortest, "0"));
    let negative = mantissa.starts_with('-');
    let digits: String = mantissa.chars().filter(char::is_ascii_digit).collect();
    let exponent: i32 = exponent.parse().unwrap_or(0);
    // the value is 0.<digits> × 10^n
    let n = exponent + 1;
    let k = digits.len() as i32;
    let body = if k <= n && n <= 21 {
        format!("{digits}{}", "0".repeat((n - k) as usize))
    } else if 0 < n && n <= 21 {
        format!("{}.{}", &digits[..n as usize], &digits[n as usize..])
    } else if -6 < n && n <= 0 {
        format!("0.{}{digits}", "0".repeat((-n) as usize))
    } else {
        let sign = if n - 1 < 0 { '-' } else { '+' };
        let power = (n - 1).abs();
        if k == 1 {
            format!("{digits}e{sign}{power}")
        } else {
            format!("{}.{}e{sign}{power}", &digits[..1], &digits[1..])
        }
    };
    if negative {
        format!("-{body}")
    } else {
        body
    }
}

struct AsAScript;

impl Formatter for AsAScript {
    fn write_f64<W: ?Sized + io::Write>(&mut self, writer: &mut W, value: f64) -> io::Result<()> {
        writer.write_all(js_number(value).as_bytes())
    }
}

/// The compact JSON text of a value, as a script writes it.
pub fn js_text(value: &Value) -> String {
    let mut text = Vec::new();
    let mut serializer = serde_json::Serializer::with_formatter(&mut text, AsAScript);
    // writing into memory does not fail, and a Value always serialises
    if value.serialize(&mut serializer).is_err() {
        return value.to_string();
    }
    String::from_utf8(text).unwrap_or_else(|_| value.to_string())
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    // expected texts: String(x) of a script engine for the same numbers
    #[test]
    fn a_number_reads_as_a_script_writes_it() {
        for (value, text) in [
            (0.000001, "0.000001"),
            (0.0000001, "1e-7"),
            (4.7e-9, "4.7e-9"),
            (0.00001, "0.00001"),
            (1.5, "1.5"),
            (-2.25, "-2.25"),
            (0.1, "0.1"),
            (123456.789, "123456.789"),
            (1e16, "10000000000000000"),
            (1e20, "100000000000000000000"),
            (1.2345678901234568e20, "123456789012345680000"),
            (1e21, "1e+21"),
            (1.5e21, "1.5e+21"),
            (-1.5e-10, "-1.5e-10"),
            (5e-324, "5e-324"),
            (1.7976931348623157e308, "1.7976931348623157e+308"),
            (0.30000000000000004, "0.30000000000000004"),
            (100.0, "100"),
            (-0.0, "0"),
        ] {
            assert_eq!(js_number(value), text);
        }
    }

    #[test]
    fn a_result_is_written_compact_with_its_keys_in_order() {
        let value = json!({"ok": true, "data": {"t": 0.000001, "n": 5, "big": 1e20, "s": "а\n\"b\"", "list": [1.5, null]}});
        assert_eq!(js_text(&value), r#"{"ok":true,"data":{"t":0.000001,"n":5,"big":100000000000000000000,"s":"а\n\"b\"","list":[1.5,null]}}"#);
    }
}
