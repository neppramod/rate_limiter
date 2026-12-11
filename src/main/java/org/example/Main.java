package org.example;

import java.time.Clock;

public class Main {
    public static void main() {

        //TokenBucket rateLimiter = new TokenBucket(3, 3);
        //SlidingWindowLog rateLimiter = new SlidingWindowLog(1000, 3);
        //TumblingWindow rateLimiter = new TumblingWindow(1000, 3);
        //SlidingWindowCounter rateLimiter = new SlidingWindowCounter(1000, 3);
        LeakyBucket rateLimiter = new LeakyBucket(3, 3);


        Clock clock = Clock.systemUTC();
        System.out.println(rateLimiter.allowRequest("1", clock.millis()));

        System.out.println(rateLimiter.allowRequest("1", clock.millis()));

        System.out.println(rateLimiter.allowRequest("1", clock.millis()));

        System.out.println(rateLimiter.allowRequest("1", clock.millis()));

        System.out.println(rateLimiter.allowRequest("1", clock.millis() + 1000));
        System.out.println(rateLimiter.allowRequest("1", clock.millis() + 1000));
        System.out.println(rateLimiter.allowRequest("1", clock.millis() + 1000));
        System.out.println(rateLimiter.allowRequest("1", clock.millis() + 1000));
    }
}