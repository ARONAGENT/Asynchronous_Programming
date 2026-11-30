package com.aronagent.AsyncProgramming;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.concurrent.*;

@SpringBootApplication
@Slf4j
@EnableScheduling
@EnableAsync
public class AsyncProgrammingApplication implements CommandLineRunner {

	@Autowired
	MyScheduler myScheduler;

	@Autowired
	MyCronSchedular myCronSchedular;

	@Autowired
	MyAsyncSchedular myAsyncSchedular;

	public static void main(String[] args) {
		SpringApplication.run(AsyncProgrammingApplication.class, args);
	}

	public void run(String... args) throws Exception {

		log.info("Task Started {}",Thread.currentThread().getName());

//		 this is the Thread Creation with the Help of Direct Executor Service Interface
		 DirectExecutors_Interface();

//		 Using ThreadPoolExecutor
		 WithThreadPoolExecutor();

//		 Using ScheduledExecutorService
		 WithScheduledExecutorService();

//		 Use of Future To Return Something with Callable rather than Runnable
			WithFuture();

//		 User of Completable Future
			withCompletableFuture();

//		 Multiple Completable Future
		combinetheCompletableFuture();

//		 Using @Scheduled annotation
		myScheduler.logMe();
		myScheduler.logYou();

//		 Using Cron Job in Schedular
		myCronSchedular.myCronSchedular();

//		 using Async
		myAsyncSchedular.myAsyncSchedular();

        log.info("Task ended {}", Thread.currentThread().getName());

	}

	static void DirectExecutors_Interface(){
		ExecutorService executor =
				Executors.newFixedThreadPool(3);
		for (int i = 1; i <= 5; i++) {
			int taskId = i;
			executor.execute(() -> {
				log.info("Task " + taskId + " executed by " + Thread.currentThread().getName());
			});
		}
		executor.shutdown();
	}

	static void WithThreadPoolExecutor(){
		ThreadPoolExecutor executor = new ThreadPoolExecutor(2,4,10,
						TimeUnit.SECONDS,new ArrayBlockingQueue<>(5));
		for (int i = 1; i <= 5; i++) {
			int finalI = i;
			executor.execute(() -> {
				log.info("Task with ThreadPoolExecutors  No :{} name :{}", finalI,Thread.currentThread().getName());
			});
		}
		executor.shutdown();
	}

	static void WithScheduledExecutorService(){
		ScheduledExecutorService scheduledExecutorService=new ScheduledThreadPoolExecutor(2);
		scheduledExecutorService.schedule(() -> {
			log.info("Scheduled task : {}", Thread.currentThread().getName());
				},3,TimeUnit.SECONDS);

		scheduledExecutorService.scheduleAtFixedRate(()->{
			log.info("Perform Task ");
		},1,2,TimeUnit.SECONDS);
	}

	static void WithFuture() throws ExecutionException, InterruptedException {
		ExecutorService executor =
				Executors.newFixedThreadPool(2);

		Future<Integer> future = executor.submit(() -> {
			log.info("Calculating... Thread name {}",Thread.currentThread().getName() );
			Thread.sleep(2000);
			return 100 + 200;
		});

		log.info("Main thread is working...");

		// Get result (waits if necessary)
		Integer result = future.get();
		log.info("Result: {}",  result);
		executor.shutdown();
	}

	static void withCompletableFuture(){
		ThreadPoolExecutor executor = new ThreadPoolExecutor(2,4,10,
				TimeUnit.SECONDS,new ArrayBlockingQueue<>(5));
		CompletableFuture<Integer> future = CompletableFuture.supplyAsync(()->{
			log.info("Calculating Salary {}",Thread.currentThread().getName());
			return 30000;
		},executor);
		CompletableFuture<Integer> result=future.thenApply((salary)->{
			log.info("Adding bonus {}",Thread.currentThread().getName());
            return salary*13;
		});
		result.thenAccept(finalSalary -> {
			try {
				Thread.sleep(3000);
			} catch (InterruptedException e) {
				throw new RuntimeException(e);
			}
			log.info("Final Salary:{} {} ", finalSalary,Thread.currentThread().getName());
		}).join();

		executor.shutdown();
	}


	static void combinetheCompletableFuture() throws InterruptedException {

		CompletableFuture<Integer> salary =
				CompletableFuture.supplyAsync(() -> 30000);

		CompletableFuture<Integer> bonus =
				CompletableFuture.supplyAsync(() -> 5000);

		CompletableFuture<Integer> total =
				salary.thenCombine(bonus, (s, b) -> s + b);

		// 4. Print the result asynchronously on a background thread (Never blocks Main)
		total.thenAcceptAsync(result -> {
			log.info("[" + Thread.currentThread().getName() + "] Total Salary: " + result);
		});

		log.info("Total Salary: {} {}",  total.join(),Thread.currentThread().getName());
	}

}
