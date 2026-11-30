import { MiddlewareConsumer, Module, NestMiddleware, NestModule } from '@nestjs/common';

export class LoggerMiddleware implements NestMiddleware {
    use(req: any, res: any, next: () => void) {
        next();
    }
}

@Module({})
export class AppModule implements NestModule {
    configure(consumer: MiddlewareConsumer) {
    consumer.apply(OtherMiddleware).forRoutes('{*splat}');
    consumer.apply(LoggerMiddleware).forRoutes('{*splat}');
}
}

class OtherMiddleware implements NestMiddleware {
    use(req: any, res: any, next: () => void) {
        next();
    }
}
