import { CanActivate, Module } from '@nestjs/common';

export class RolesGuard implements CanActivate {
    canActivate(): boolean {
        return true;
    }
}

function buildProviders() {
    return [];
}

@Module({ providers: buildProviders() })
export class AppModule {}
