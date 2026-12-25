using System; using System.IO; using System.Linq;
class A { static void Main(string[] a) {
 string f = Environment.GetEnvironmentVariable("FAKE"), s = string.Join(" ", a);
 var off = File.Exists(f) ? File.ReadAllLines(f).ToList() : new System.Collections.Generic.List<string>();
 var all = File.ReadAllLines(f + ".all");
 if (s == "devices") Console.WriteLine("List of devices attached\nABC123\tdevice\n");
 else if (s.Contains("getprop")) Console.WriteLine("P022");
 else if (s.EndsWith("packages -e")) foreach (var p in all.Except(off)) Console.WriteLine("package:" + p);
 else if (s.EndsWith("packages -d")) foreach (var p in off) Console.WriteLine("package:" + p);
 else if (s.Contains("disable-user")) { if (!s.Contains("cleanmaster")) off.Add(a.Last()); File.WriteAllLines(f, off); }
 else if (s.Contains("pm enable")) { off.Remove(a.Last()); File.WriteAllLines(f, off); }
}}