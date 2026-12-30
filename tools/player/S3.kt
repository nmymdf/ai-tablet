package app.xiaobao
object Core { val t0=System.currentTimeMillis(); fun log(s:String){ println("  [%.2f] %s".format((System.currentTimeMillis()-t0)/1000.0,s)) } }
object BuildConfig { const val HOOKS=false }
