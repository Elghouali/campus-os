"""CI-only round-trip of both PostgreSQL databases into separate temporary databases."""
import os, subprocess, tempfile
from pathlib import Path
DATABASES={"campus-db":("campus",["users","authorities","campus_club","campus_event","campus_request","campus_request_item","campus_event_history","campus_request_history","campus_media","campus_notice_read","campus_club_visual","flyway_schema_history"]),
"inventory-db":("inventory",["inventory_resource","inventory_occupancy","inventory_allocation","inventory_operation","inventory_allocation_lock","flyway_schema_history"])}
def call(service,*args,**kwargs):
    return subprocess.run(["docker","compose","exec","-T",service,*args],check=True,**kwargs)
def fingerprint(service,user,database,table):
    q=f"select count(*)::text || ':' || md5(coalesce(string_agg(row_to_json(t)::text, E'\\n' order by row_to_json(t)::text),'')) from {table} t"
    return call(service,"psql","-X","-At","-v","ON_ERROR_STOP=1","-U",user,"-d",database,"-c",q,stdout=subprocess.PIPE,text=True).stdout.strip()
def main():
    if os.environ.get("GITHUB_ACTIONS")!="true":raise RuntimeError("Only run on an isolated CI stack")
    subprocess.run(["docker","compose","stop","reservation-service","inventory-service"],check=True)
    try:
        with tempfile.TemporaryDirectory() as temp:
            for service,(user,tables) in DATABASES.items():
                restored=user+"_restore_ci"
                dump=Path(temp)/(user+".dump")
                with dump.open("wb") as out:call(service,"pg_dump","-U",user,"-Fc",user,stdout=out)
                call(service,"createdb","-U",user,restored)
                try:
                    with dump.open("rb") as src:call(service,"pg_restore","--exit-on-error","-U",user,"-d",restored,stdin=src)
                    if user == "campus":
                        assert int(fingerprint(service,user,user,"campus_club_visual").split(":",1)[0]) >= 2, "Visual backup fixture missing"
                    for table in tables:
                        assert fingerprint(service,user,user,table)==fingerprint(service,user,restored,table),f"Restore mismatch: {table}"
                    print(f"OK: {user} restored and {len(tables)} table fingerprints verified",flush=True)
                finally:call(service,"dropdb","-U",user,restored)
    finally:subprocess.run(["docker","compose","start","inventory-service","reservation-service"],check=True)
if __name__=="__main__":main()
