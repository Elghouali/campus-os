"""Verify effective Compose port configuration and running container bindings."""
import json
import os
import subprocess
import sys


def compose(*args, env=None):
    return subprocess.check_output(["docker", "compose", *args], env=env, text=True).strip()


def require(condition, message):
    if not condition:
        raise RuntimeError(message)


def check_config(port):
    env = os.environ.copy()
    if port == 8080:
        env.pop("WEB_PORT", None)
    else:
        env["WEB_PORT"] = str(port)
    services = json.loads(compose("config", "--format", "json", env=env))["services"]
    web_ports = services["reservation-service"].get("ports", [])
    require(len(web_ports) == 1, "Only one web port should be published")
    published = web_ports[0]
    require(published["host_ip"] == "127.0.0.1" and str(published["published"]) == str(port)
            and published["target"] == 8080 and published["protocol"] == "tcp",
            f"Unexpected Compose web binding for host port {port}")
    for service in ("inventory-service", "inventory-db", "campus-db"):
        require(not services[service].get("ports"), f"{service} must not publish ports")
    print(f"OK: Compose config publishes 127.0.0.1:{port} -> web:8080 only", flush=True)


def check_running():
    for service, expected in (
        ("reservation-service", {"8080/tcp": [{"HostIp": "127.0.0.1",
                                              "HostPort": os.environ.get("WEB_PORT", "8080")}]}),
        ("inventory-service", {}),
        ("inventory-db", {}),
        ("campus-db", {}),
    ):
        container = compose("ps", "-q", service)
        require(bool(container), f"{service} is not running")
        raw = subprocess.check_output(
            ["docker", "inspect", "--format", "{{json .HostConfig.PortBindings}}", container],
            text=True,
        )
        require((json.loads(raw) or {}) == expected, f"Unexpected runtime port mapping for {service}")
    for service in ("reservation-service", "inventory-service"):
        container = compose("ps", "-q", service)
        details = json.loads(subprocess.check_output(["docker","inspect",container],text=True))[0]
        host = details["HostConfig"]
        require(host["ReadonlyRootfs"],f"{service} rootfs must be read-only")
        require("ALL" in (host.get("CapDrop") or []),f"{service} must drop all capabilities")
        require(any(s.startswith("no-new-privileges") for s in (host.get("SecurityOpt") or [])),f"{service} must prevent privilege escalation")
        require(details["Config"]["User"]=="10001:10001",f"{service} must run as designated non-root user")
        require(not host["Privileged"],f"{service} must not be privileged")
    print("OK: only the web container publishes a host port at runtime; app container restrictions verified", flush=True)


if __name__ == "__main__":
    if sys.argv[1:] == ["running"]:
        check_running()
    else:
        check_config(8080)
        check_config(8082)
