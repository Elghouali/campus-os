package ma.enset.reservations.reservation;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import java.nio.file.Files;
import java.nio.file.Path;

@Configuration
@ConditionalOnProperty(name="campus.metrics.enabled",havingValue="true")
class ContainerMetrics {
    private static double read(String file) {
        try{return Double.parseDouble(Files.readString(Path.of("/sys/fs/cgroup",file)).strip());}
        catch(Exception ex){return Double.NaN;}
    }
    private static double cpuSeconds() {
        try{return Files.readAllLines(Path.of("/sys/fs/cgroup/cpu.stat")).stream()
            .filter(s->s.startsWith("usage_usec ")).mapToDouble(s->Double.parseDouble(s.split("\\s+")[1])/1_000_000).findFirst().orElse(Double.NaN);}
        catch(Exception ex){return Double.NaN;}
    }
    @Bean MeterBinder cgroupMetrics(){
        return registry->{
            Gauge.builder("campus.container.memory.current",()->read("memory.current")).baseUnit("bytes").register(registry);
            Gauge.builder("campus.container.memory.limit",()->read("memory.max")).baseUnit("bytes").register(registry);
            FunctionCounter.builder("campus.container.cpu",this,unused->cpuSeconds()).baseUnit("seconds").register(registry);
        };
    }
}
